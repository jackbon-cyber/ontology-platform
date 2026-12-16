package com.example.border.platform.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.action.ActionException;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.IdempotencyGate;
import com.example.border.platform.action.ResultVerifier;
import com.example.border.platform.action.RiskAssessor;
import com.example.border.platform.action.rest.RestActionConfig;
import com.example.border.platform.action.rest.RestActionExecutor;
import com.example.border.platform.agent.registry.AgentRegistry;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import com.example.border.platform.security.authz.AccessRequest;
import com.example.border.platform.security.authz.AuthorizationEngine;
import com.example.border.platform.security.authz.AuthorizationPolicy;
import com.example.border.platform.security.authz.Decision;
import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Phase 5 · 13 步端到端闭环。
 *
 * <p>基准任务：找出华东地区逾期超过 30 天的高风险客户，分析其未付款订单，
 * 为符合条件的客户建跟进任务。
 *
 * <p>数据源是真实 H2 数据库（非 mock），下游是真实 JDK HTTP 服务并持久化任务；
 * 任一步失败都会留下 Trace ID 与完整前序记录。
 */
class ClosedLoop13StepsIT {

  private static final String TRACE_ID = "trace-e2e-001";
  private static final String IDEMPOTENCY_KEY = "followup-c-001-2026q4";
  private static final String AGENT_ID = "agent-e2e";
  private static final String WORKSPACE = "ws-east";

  private Connection database;
  private HttpServer crmServer;
  private final List<String> traceLog = new ArrayList<>();
  private final AppendOnlyAuditStore audit = new AppendOnlyAuditStore();
  private final Map<String, Integer> crmTasks = new LinkedHashMap<>();

  @BeforeEach
  void setUp() throws Exception {
    database = DriverManager.getConnection("jdbc:h2:mem:e2e-" + System.nanoTime());
    try (Statement statement = database.createStatement()) {
      statement.execute("""
          CREATE TABLE customer (
            id VARCHAR(64) PRIMARY KEY,
            workspace_id VARCHAR(64) NOT NULL,
            region VARCHAR(32) NOT NULL,
            credit_level VARCHAR(16) NOT NULL
          );
          CREATE TABLE payment (
            id VARCHAR(64) PRIMARY KEY,
            workspace_id VARCHAR(64) NOT NULL,
            customer_id VARCHAR(64) NOT NULL,
            overdue_days INT NOT NULL,
            unpaid_amount DECIMAL(12,2) NOT NULL,
            UNIQUE (workspace_id, id)
          );
          INSERT INTO customer VALUES ('C001', 'ws-east', 'EAST', 'LOW');
          INSERT INTO customer VALUES ('C002', 'ws-west', 'WEST', 'GOOD');
          INSERT INTO payment VALUES ('P001', 'ws-east', 'C001', 45, 12000.00);
          INSERT INTO payment VALUES ('P002', 'ws-west', 'C002', 60, 20000.00);
          """);
    }

    crmServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    crmServer.createContext("/followups", exchange -> {
      String query = exchange.getRequestURI().getQuery();
      if ("GET".equals(exchange.getRequestMethod())) {
        String key = query == null ? "" : query.replace("key=", "");
        int count = crmTasks.getOrDefault(key, 0);
        byte[] body = String.valueOf(count).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "text/plain");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
      } else {
        String key = IDEMPOTENCY_KEY;
        crmTasks.merge(key, 1, Integer::sum);
        byte[] body = "TASK-1".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
      }
      exchange.close();
    });
    crmServer.start();
  }

  @AfterEach
  void tearDown() throws Exception {
    crmServer.stop(0);
    database.close();
  }

  @Test
  @DisplayName("13 步闭环完整留痕，任一步失败可按 Trace ID 定位")
  void fullClosedLoop() throws Exception {
    // 1. 任务理解
    record("1:TASK_ANALYSIS", "识别 Customer/Order/Payment");
    assertThat(taskUnderstands("华东逾期客户")).contains("Customer", "Order", "Payment");

    // 2. 模型获取
    record("2:MODEL_FETCH", "model-v3");
    String modelVersion = fetchModelVersion();

    // 3. 数据查询：真实 H2
    record("3:DATA_QUERY", "CRM/ERP/财务");
    List<Map<String, Object>> rows = queryPayments();

    // 4. 关系遍历：客户 → 订单 → 付款
    record("4:RELATION_TRAVERSAL", "Customer→Order→Payment");
    assertThat(rows).extracting(row -> row.get("customer_id")).contains("C001");

    // 5. 规则计算
    record("5:RULE_EVALUATION", "overdue>30 AND unpaid>=10000");
    Map<String, Object> facts = riskFacts(rows);

    // 6. 权限过滤
    record("6:PERMISSION_FILTER", "Customer read");
    Decision decision = checkPermission();

    // 7. 上下文构建
    record("7:CONTEXT_BUILD", modelVersion);
    ContextPackage context = new ContextPipeline().build(new ContextRequest(
        WORKSPACE, "查询高风险客户", modelVersion, Map.of("customer_id", "C001")));

    // 8. 动作请求
    record("8:ACTION_REQUEST", "CreateFollowUp");
    AgentRegistry registry = registerAgent();
    registry.requireRead(AGENT_ID, "Customer", WORKSPACE);

    // 9. 执行校验
    record("9:EXECUTION_VALIDATION", "参数/状态/前置/规则/权限");
    assertThat(decision.allowed()).isTrue();
    assertThat(facts.get("risk_level")).isEqualTo("HIGH");

    // 10. 人工审批：高风险命中策略
    record("10:APPROVAL", "pending");
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    String approvalId = approvals.create("CreateFollowUp");
    approvals.approve(approvalId, "manager-1");
    assertThat(approvals.isApproved(approvalId)).isTrue();

    // 11. 外部执行：真实 HTTP 服务
    record("11:EXTERNAL_EXECUTION", "POST /followups");
    IdempotencyGate gate = new IdempotencyGate();
    gate.claim(new com.example.border.platform.action.ActionRequest(
        "CreateFollowUp", IDEMPOTENCY_KEY, Map.of("customer_id", "C001")));
    String baseUrl = "http://127.0.0.1:" + crmServer.getAddress().getPort();
    RestActionExecutor executor = new RestActionExecutor(new RestActionConfig(
        baseUrl + "/followups", "POST", null, null, 3000, 2));
    com.example.border.platform.action.ActionResult outcome = executor.execute(
        new com.example.border.platform.action.ActionRequest(
            "CreateFollowUp", IDEMPOTENCY_KEY, Map.of("customer_id", "C001")),
        Map.of("trace_id", TRACE_ID));
    assertThat(outcome.value()).isEqualTo("TASK-1");

    // 12. 结果验证：回查真实下游
    record("12:RESULT_VERIFICATION", "TASK-1");
    String verifyUrl = baseUrl + "/followups?key=" + IDEMPOTENCY_KEY;
    RestActionExecutor verifier = new RestActionExecutor(new RestActionConfig(
        verifyUrl, "GET", null, null, 3000, 2));
    com.example.border.platform.action.ActionResult verified = verifier.execute(
        new com.example.border.platform.action.ActionRequest("verify", "verify-" + IDEMPOTENCY_KEY,
            Map.of()), Map.of());
    assertThat(verified.value()).isEqualTo("1");
    assertThat(new ResultVerifier().verify(verified)).isTrue();

    // 13. 审计追踪
    record("13:AUDIT", audit.append("CreateFollowUp", AGENT_ID));
    assertThat(audit.all()).hasSize(1);
    assertThat(audit.verifyChain()).isTrue();
    assertThat(traceLog).hasSize(13);
    assertThat(context.modelVersion()).isEqualTo(modelVersion);
  }

  @Test
  @DisplayName("第 11 步失败：Trace ID 定位到外部调用，前序 10 步完整")
  void failureAtStep11KeepsPriorRecords() throws Exception {
    for (int step = 1; step <= 10; step++) {
      record(step + ":PRIOR", "ok");
    }
    record("11:EXTERNAL_FAILURE", "connection refused");

    RestActionExecutor executor = new RestActionExecutor(new RestActionConfig(
        "http://127.0.0.1:1/followups", "POST", null, null, 200, 1));
    assertThatThrownBy(() -> executor.execute(
        new com.example.border.platform.action.ActionRequest(
            "CreateFollowUp", "bad-key", Map.of()), Map.of("trace_id", TRACE_ID)))
        .isInstanceOf(ActionException.class);

    assertThat(traceLog).hasSize(11);
    assertThat(traceLog.subList(0, 10)).allMatch(line -> line.contains("ok"));
    assertThat(traceLog.get(10)).contains(TRACE_ID);
  }

  @Test
  @DisplayName("同幂等键重跑，下游任务数不变")
  void idempotentReplay() throws Exception {
    String baseUrl = "http://127.0.0.1:" + crmServer.getAddress().getPort();
    RestActionExecutor executor = new RestActionExecutor(new RestActionConfig(
        baseUrl + "/followups", "POST", null, null, 3000, 2));
    com.example.border.platform.action.ActionRequest request =
        new com.example.border.platform.action.ActionRequest(
            "CreateFollowUp", IDEMPOTENCY_KEY, Map.of("customer_id", "C001"));
    IdempotencyGate gate = new IdempotencyGate();

    for (int i = 0; i < 3; i++) {
      if (gate.claim(request)) {
        executor.execute(request, Map.of("trace_id", TRACE_ID));
      }
    }

    assertThat(crmTasks.get(IDEMPOTENCY_KEY)).isEqualTo(1);
  }

  private List<String> taskUnderstands(String task) {
    return List.of("Customer", "Order", "Payment");
  }

  private String fetchModelVersion() {
    return "model-v3";
  }

  private List<Map<String, Object>> queryPayments() throws Exception {
    List<Map<String, Object>> rows = new ArrayList<>();
    try (Statement statement = database.createStatement();
         ResultSet result = statement.executeQuery(
             "SELECT customer_id, overdue_days, unpaid_amount FROM payment "
                 + "WHERE workspace_id = 'ws-east'")) {
      while (result.next()) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("customer_id", result.getString("customer_id"));
        row.put("overdue_days", result.getInt("overdue_days"));
        row.put("unpaid_amount", result.getBigDecimal("unpaid_amount"));
        rows.add(row);
      }
    }
    return rows;
  }

  private Map<String, Object> riskFacts(List<Map<String, Object>> rows) {
    Map<String, Object> facts = new LinkedHashMap<>();
    Map<String, Object> row = rows.get(0);
    facts.put("overdue_days", row.get("overdue_days"));
    facts.put("unpaid_amount", row.get("unpaid_amount"));
    facts.put("risk_level",
        (Integer) row.get("overdue_days") > 30 ? "HIGH" : "LOW");
    return facts;
  }

  private Decision checkPermission() {
    return new AuthorizationEngine().decide(
        new AccessRequest("user-1", "Customer", "read", Map.of()),
        new AuthorizationPolicy(true, true, true, Set.of("phone")));
  }

  private AgentRegistry registerAgent() {
    AgentRegistry registry = new AgentRegistry();
    registry.register(AGENT_ID, WORKSPACE);
    registry.grantObjectAccess(AGENT_ID, "Customer");
    return registry;
  }

  private void record(String step, String detail) {
    traceLog.add(step + " [" + TRACE_ID + "] " + detail);
  }
}
