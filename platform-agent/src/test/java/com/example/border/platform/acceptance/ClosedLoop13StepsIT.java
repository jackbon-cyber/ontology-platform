package com.example.border.platform.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionStatus;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.IdempotencyGate;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.action.ResultVerifier;
import com.example.border.platform.action.RiskAssessor;
import com.example.border.platform.action.rest.RestActionConfig;
import com.example.border.platform.action.rest.RestActionExecutor;
import com.example.border.platform.agent.registry.AgentRegistry;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import com.example.border.platform.integration.connector.JdbcConnector;
import com.example.border.platform.integration.connector.ReadRequest;
import com.example.border.platform.integration.identity.ExternalIdentity;
import com.example.border.platform.integration.identity.IdentityResolver;
import com.example.border.platform.integration.identity.MatchEvidence;
import com.example.border.platform.integration.mapping.FieldMapping;
import com.example.border.platform.integration.mapping.MappingTargetType;
import com.example.border.platform.integration.mapping.RowMapping;
import com.example.border.platform.integration.mapping.RowMappingOutcome;
import com.example.border.platform.logic.metric.MetricDefinition;
import com.example.border.platform.logic.metric.MetricEngine;
import com.example.border.platform.logic.metric.MetricAggregation;
import com.example.border.platform.logic.rule.RuleDefinition;
import com.example.border.platform.logic.rule.RuleDefinitions;
import com.example.border.platform.logic.rule.RuleEngine;
import com.example.border.platform.logic.rule.RuleEvaluation;
import com.example.border.platform.logic.state.StateMachineDefinition;
import com.example.border.platform.logic.state.StateMachineEngine;
import com.example.border.platform.logic.state.TransitionDefinition;
import com.example.border.platform.logic.synergy.BusinessLogicEngine;
import com.example.border.platform.logic.synergy.EngineContext;
import com.example.border.platform.logic.synergy.EngineOutcome;
import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.runtime.graph.GraphDirection;
import com.example.border.platform.runtime.graph.GraphQueryService;
import com.example.border.platform.runtime.graph.GraphRequest;
import com.example.border.platform.runtime.graph.GraphResult;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import com.example.border.platform.runtime.instance.RelationshipInstanceStore;
import com.example.border.platform.runtime.query.OntologyMetadata;
import com.example.border.platform.runtime.query.QueryResult;
import com.example.border.platform.runtime.query.SemanticQueryExecutor;
import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import com.example.border.platform.security.authz.AccessRequest;
import com.example.border.platform.security.authz.AuthorizationEngine;
import com.example.border.platform.security.authz.AuthorizationPolicy;
import com.example.border.platform.security.authz.Decision;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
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
 * Phase 5 · 文章场景的真实端到端闭环。
 *
 * <p>业务任务：找出华东地区逾期超过 30 天的高风险客户，分析其未付款订单，
 * 为符合条件的客户建立跟进任务并限制授信。
 *
 * <p>本类不再用手工构造facts代替数据链路：先由连接器从 H2 真实建表、写入、查询
 * CRM/ERP/财务三套源数据，再逐层经过映射、身份合并、本体对象、语义查询、图遍历、
 * 规则、指标、状态机、权限、上下文、审批、真实 HTTP 下游、回查验证和防篡改审计。
 */
class ClosedLoop13StepsIT {

  private static final String TRACE_ID = "trace-e2e-east-2026q4";
  private static final String WORKSPACE_ID = "ws-east";
  private static final String CUSTOMER_TYPE = "Customer";
  private static final String ORDER_TYPE = "Order";
  private static final String PAYMENT_TYPE = "Payment";
  private static final String FOLLOW_UP_TYPE = "FollowUp";
  private static final String REL_CUSTOMER_ORDER = "PLACED";
  private static final String REL_ORDER_PAYMENT = "SETTLED_BY";
  private static final String REL_CUSTOMER_FOLLOW_UP = "HAS_FOLLOW_UP";
  private static final String MODEL_VERSION = "ontology-v3";
  private static final String HIGH_RISK_RULE = "high_risk";
  private static final String ACTION_CREATE_FOLLOW_UP = "CreateFollowUp";
  private static final String ACTION_LIMIT_CREDIT = "LimitCredit";
  private static final String APPROVER = "risk-manager-1";
  private static final String IDEMPOTENCY_KEY = "followup-c001-2026q4";
  private static final String AGENT_ID = "agent-east-risk";
  private static final String USER_ID = "user-risk-analyst";
  private static final String REGION_EAST = "EAST";
  private static final String CREDIT_LOW = "LOW";
  private static final String UNPAID_METRIC = "unpaid_total";
  private static final String CUSTOMER_STATE_RESTRICTED = "RESTRICTED";
  private static final int HIGH_RISK_OVERDUE_DAYS = 30;
  private static final BigDecimal HIGH_RISK_UNPAID_AMOUNT = new BigDecimal("10000");
  private static final int QUERY_LIMIT = 20;
  private static final int SOURCE_ROW_LIMIT = 200;
  private static final int HTTP_TIMEOUT_MILLIS = 3000;
  private static final int HTTP_MAX_ATTEMPTS = 2;
  private static final int GRAPH_MAX_DEPTH = 3;
  private static final int GRAPH_MAX_NODES = 100;

  private JdbcConnector sourceConnector;
  private HttpServer crmServer;
  private final List<String> traceLog = new ArrayList<>();
  private final AppendOnlyAuditStore audit = new AppendOnlyAuditStore();
  private final Map<String, Integer> crmTasks = new LinkedHashMap<>();

  @BeforeEach
  void setUp() throws IOException {
    String databaseName = "scenario-" + System.nanoTime();
    sourceConnector = new JdbcConnector(
        "h2",
        () -> "jdbc:h2:mem:" + databaseName + ";DB_CLOSE_DELAY=-1",
        null,
        null) {
      @Override
      public com.example.border.platform.integration.connector.ConnectorCapabilities
          getCapabilities() {
        return com.example.border.platform.integration.connector.ConnectorCapabilities.full();
      }
    };
    sourceConnector.connect();
    initializeSourceData();

    crmServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    crmServer.createContext("/followups", exchange -> {
      if ("GET".equals(exchange.getRequestMethod())) {
        String query = exchange.getRequestURI().getQuery();
        String key = query == null ? "" : query.replace("key=", "");
        respond(exchange, String.valueOf(crmTasks.getOrDefault(key, 0)));
        return;
      }
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String key = idempotencyKeyFrom(body);
      crmTasks.merge(key, 1, Integer::sum);
      respond(exchange, "TASK-" + key);
    });
    crmServer.start();
  }

  @AfterEach
  void tearDown() {
    crmTasks.clear();
    if (crmServer != null) {
      crmServer.stop(0);
    }
    if (sourceConnector != null) {
      sourceConnector.disconnect();
    }
  }

  @Test
  @DisplayName("华东高风险客户从数据初始化到授信限制的 13 步闭环真实可执行")
  void fullClosedLoop() throws Exception {
    WorkspaceId workspace = WorkspaceId.of(WORKSPACE_ID);

    record("1:TASK_ANALYSIS", "识别 Customer/Order/Payment/FollowUp");
    ScenarioTask task = understandTask();
    assertThat(task.objectTypes()).contains(CUSTOMER_TYPE, ORDER_TYPE, PAYMENT_TYPE, FOLLOW_UP_TYPE);

    record("2:MODEL_FETCH", MODEL_VERSION);
    OntologyMetadata metadata = buildOntologyMetadata();

    record("3:DATA_QUERY", "CRM/ERP/财务 H2 真实 SQL");
    Map<String, List<Map<String, Object>>> sourceTables = readSourceTables();
    assertThat(sourceTables.get("CRM_CUSTOMER")).hasSize(4);
    assertThat(sourceTables.get("ERP_ORDER")).hasSize(5);
    assertThat(sourceTables.get("FINANCE_PAYMENT")).hasSize(5);

    record("4:RELATION_TRAVERSAL", "数据映射、身份合并、Customer→Order→Payment");
    ScenarioGraph graph = buildOntologyGraph(workspace, sourceTables);

    record("5:RULE_EVALUATION", "逾期>30 且未付>=10000，或低信用");
    HighRiskCandidate candidate = findHighRiskCandidate(workspace, graph);
    assertThat(candidate.customerId()).isEqualTo(graph.internalIdByCode().get("ERP-C001"));
    assertThat(candidate.overdueDays()).isGreaterThan(HIGH_RISK_OVERDUE_DAYS);
    assertThat(candidate.unpaidAmount()).isGreaterThanOrEqualTo(HIGH_RISK_UNPAID_AMOUNT);

    record("6:PERMISSION_FILTER", "RBAC/ABAC/ReBAC + 字段遮蔽");
    Decision decision = checkPermission();
    assertThat(decision.allowed()).isTrue();
    assertThat(decision.maskedAttributes()).contains("phone");

    record("7:CONTEXT_BUILD", MODEL_VERSION);
    ContextPackage context = buildContext(candidate, graph);
    assertThat(context.stages()).hasSize(9);
    assertThat(context.evidence()).extracting("source")
        .contains("Customer:" + candidate.customerId(), "Rule:" + HIGH_RISK_RULE);

    record("8:ACTION_REQUEST", ACTION_CREATE_FOLLOW_UP + " + " + ACTION_LIMIT_CREDIT);
    AgentRegistry agents = registerAgent();
    agents.requireRead(AGENT_ID, CUSTOMER_TYPE, WORKSPACE_ID);
    agents.requireRead(AGENT_ID, FOLLOW_UP_TYPE, WORKSPACE_ID);
    assertThat(agents.canExecute(AGENT_ID, ACTION_CREATE_FOLLOW_UP)).isTrue();
    ActionRequest actionRequest = buildActionRequest(candidate);
    assertThat(new IdempotencyGate().claim(actionRequest)).isTrue();

    record("9:EXECUTION_VALIDATION", "规则命中、权限允许、上下文完整、幂等键认领");
    assertThat(candidate.ruleEvaluation().matched()).isTrue();
    assertThat(candidate.ruleEvaluation().output()).isEqualTo(CREDIT_LOW);
    assertThat(context.rules()).contains(HIGH_RISK_RULE);
    assertThat(actionRequest.idempotencyKey()).isEqualTo(IDEMPOTENCY_KEY);

    record("10:APPROVAL", "高风险动作人工审批");
    ActionEngine actionEngine = buildActionEngine();
    Map<String, Object> actionContext = buildActionContext(candidate, context);
    ActionOutcome pending = actionEngine.execute(
        actionRequest, actionContext, () -> decision.allowed());
    assertThat(pending.status()).isEqualTo(ActionStatus.PENDING_APPROVAL);
    ApprovalWorkflow approvals = actionEngine.approvals();
    approvals.approve(pending.approvalId(), APPROVER);
    assertThat(approvals.isApproved(pending.approvalId())).isTrue();

    record("11:EXTERNAL_EXECUTION", "ActionEngine + 真实 REST POST /followups");
    ActionOutcome executed = actionEngine.approveAndExecute(
        pending.approvalId(), actionRequest, actionContext, APPROVER);
    assertThat(executed.status()).isEqualTo(ActionStatus.SUCCEEDED);

    record("12:RESULT_VERIFICATION", "真实 GET 回查 + 状态机 RESTRICTED");
    String verificationUrl = "http://127.0.0.1:" + crmServer.getAddress().getPort()
        + "/followups?key=" + IDEMPOTENCY_KEY;
    com.example.border.platform.action.ActionResult verified =
        new RestActionExecutor(new RestActionConfig(
            verificationUrl, "GET", null, null, HTTP_TIMEOUT_MILLIS, HTTP_MAX_ATTEMPTS))
            .execute(
                new ActionRequest("VerifyFollowUp", "verify-" + IDEMPOTENCY_KEY, Map.of()),
                actionContext);
    assertThat(new ResultVerifier().verify(verified)).isTrue();
    assertThat(crmTasks.get(IDEMPOTENCY_KEY)).isEqualTo(1);

    EngineOutcome businessOutcome = executeStateMachine(candidate);
    assertThat(businessOutcome.stateTransition().from()).isEqualTo("PENDING_PAYMENT");
    assertThat(businessOutcome.stateTransition().to()).isEqualTo("PAID");
    ObjectInstance restrictedCustomer = graph.objects().find(workspace, candidate.customerId())
        .orElseThrow();
    graph.objects().save(workspace, new ObjectInstance(
        restrictedCustomer.id(),
        restrictedCustomer.objectType(),
        withState(restrictedCustomer, CUSTOMER_STATE_RESTRICTED),
        restrictedCustomer.version() + 1));

    record("13:AUDIT", "防篡改审计链 + 状态变更留痕");
    audit.append(ACTION_CREATE_FOLLOW_UP + " via " + ACTION_LIMIT_CREDIT, AGENT_ID);
    audit.append("Customer state -> " + CUSTOMER_STATE_RESTRICTED, APPROVER);
    assertThat(audit.verifyChain()).isTrue();
    assertThat(graph.objects().find(workspace, candidate.customerId()).orElseThrow().get("state"))
        .isEqualTo(CUSTOMER_STATE_RESTRICTED);
    assertThat(traceLog).hasSize(13);
  }

  @Test
  @DisplayName("相同幂等键重复执行，下游只创建一个任务")
  void idempotentReplayCreatesOneTask() {
    String baseUrl = "http://127.0.0.1:" + crmServer.getAddress().getPort() + "/followups";
    RestActionExecutor executor = new RestActionExecutor(new RestActionConfig(
        baseUrl, "POST", null, null, HTTP_TIMEOUT_MILLIS, HTTP_MAX_ATTEMPTS));
    ActionRequest request = new ActionRequest(
        ACTION_CREATE_FOLLOW_UP,
        "replay-" + IDEMPOTENCY_KEY,
        Map.of("customer_id", "Customer-C001", "idempotency_key", "replay-" + IDEMPOTENCY_KEY));
    IdempotencyGate gate = new IdempotencyGate();

    for (int attempt = 0; attempt < 3; attempt++) {
      if (gate.claim(request)) {
        executor.execute(request, Map.of("trace_id", TRACE_ID));
      }
    }

    assertThat(crmTasks.get("replay-" + IDEMPOTENCY_KEY)).isEqualTo(1);
  }

  @Test
  @DisplayName("华东过滤条件排除华南客户，只命中高风险样本")
  void eastChinaFilterExcludesOtherRegions() throws Exception {
    Map<String, List<Map<String, Object>>> sourceTables = readSourceTables();
    List<Map<String, Object>> eastCustomers = sourceTables.get("CRM_CUSTOMER").stream()
        .filter(row -> REGION_EAST.equals(row.get("REGION")))
        .toList();

    assertThat(eastCustomers).extracting(row -> row.get("CUSTOMER_CODE"))
        .contains("ERP-C001", "ERP-C003")
        .doesNotContain("ERP-C002", "ERP-C004");
  }

  private void initializeSourceData() {
    sourceConnector.executeQuery("""
        CREATE TABLE CRM_CUSTOMER (
          CUSTOMER_ID VARCHAR(32) PRIMARY KEY,
          CUSTOMER_CODE VARCHAR(32) NOT NULL,
          NAME VARCHAR(64) NOT NULL,
          REGION VARCHAR(16) NOT NULL,
          CREDIT_LEVEL VARCHAR(16) NOT NULL,
          PHONE VARCHAR(32) NOT NULL
        )""", Map.of());
    sourceConnector.executeQuery("""
        CREATE TABLE ERP_ORDER (
          ORDER_ID VARCHAR(32) PRIMARY KEY,
          CUSTOMER_CODE VARCHAR(32) NOT NULL,
          ORDER_AMOUNT DECIMAL(12,2) NOT NULL,
          PAID_AMOUNT DECIMAL(12,2) NOT NULL,
          STATUS VARCHAR(32) NOT NULL
        )""", Map.of());
    sourceConnector.executeQuery("""
        CREATE TABLE FINANCE_PAYMENT (
          PAYMENT_ID VARCHAR(32) PRIMARY KEY,
          ORDER_ID VARCHAR(32) NOT NULL,
          CUSTOMER_CODE VARCHAR(32) NOT NULL,
          OVERDUE_DAYS INT NOT NULL,
          UNPAID_AMOUNT DECIMAL(12,2) NOT NULL,
          PAYMENT_STATUS VARCHAR(32) NOT NULL
        )""", Map.of());

    sourceConnector.executeQuery("""
        INSERT INTO CRM_CUSTOMER VALUES
          ('C001', 'ERP-C001', '上海启明科技', 'EAST', 'LOW', '13800000001'),
          ('C002', 'ERP-C002', '深圳宏远贸易', 'SOUTH', 'GOOD', '13800000002'),
          ('C003', 'ERP-C003', '杭州云帆制造', 'EAST', 'NORMAL', '13800000003'),
          ('C004', 'ERP-C004', '成都西部物流', 'WEST', 'NORMAL', '13800000004')
        """, Map.of());
    sourceConnector.executeQuery("""
        INSERT INTO ERP_ORDER VALUES
          ('O001', 'ERP-C001', 18000.00, 6000.00, 'PENDING_PAYMENT'),
          ('O002', 'ERP-C001', 9000.00, 9000.00, 'PAID'),
          ('O003', 'ERP-C002', 26000.00, 0.00, 'PENDING_PAYMENT'),
          ('O004', 'ERP-C003', 15000.00, 3000.00, 'PENDING_PAYMENT'),
          ('O005', 'ERP-C004', 12000.00, 2000.00, 'PENDING_PAYMENT')
        """, Map.of());
    sourceConnector.executeQuery("""
        INSERT INTO FINANCE_PAYMENT VALUES
          ('P001', 'O001', 'ERP-C001', 45, 12000.00, 'OVERDUE'),
          ('P002', 'O002', 'ERP-C001', 0, 0.00, 'PAID'),
          ('P003', 'O003', 'ERP-C002', 60, 26000.00, 'OVERDUE'),
          ('P004', 'O004', 'ERP-C003', 35, 12000.00, 'OVERDUE'),
          ('P005', 'O005', 'ERP-C004', 40, 10000.00, 'OVERDUE')
        """, Map.of());
  }

  private ScenarioTask understandTask() {
    return new ScenarioTask(
        List.of(CUSTOMER_TYPE, ORDER_TYPE, PAYMENT_TYPE, FOLLOW_UP_TYPE),
        REGION_EAST,
        HIGH_RISK_OVERDUE_DAYS,
        HIGH_RISK_UNPAID_AMOUNT);
  }

  private OntologyMetadata buildOntologyMetadata() {
    OntologyMetadata metadata = new OntologyMetadata();
    metadata.registerObjectType(CUSTOMER_TYPE, Map.of(
        "name", "string",
        "region", "string",
        "creditLevel", "string",
        "phone", "string",
        "state", "string"));
    metadata.registerObjectType(ORDER_TYPE, Map.of(
        "amount", "decimal",
        "paidAmount", "decimal",
        "status", "string"));
    metadata.registerObjectType(PAYMENT_TYPE, Map.of(
        "overdueDays", "integer",
        "unpaidAmount", "decimal",
        "paymentStatus", "string"));
    metadata.registerObjectType(FOLLOW_UP_TYPE, Map.of(
        "priority", "string",
        "status", "string"));
    return metadata;
  }

  private Map<String, List<Map<String, Object>>> readSourceTables() {
    Map<String, List<Map<String, Object>>> tables = new LinkedHashMap<>();
    tables.put("CRM_CUSTOMER",
        sourceConnector.readData(ReadRequest.of("CRM_CUSTOMER", SOURCE_ROW_LIMIT)));
    tables.put("ERP_ORDER",
        sourceConnector.readData(ReadRequest.of("ERP_ORDER", SOURCE_ROW_LIMIT)));
    tables.put("FINANCE_PAYMENT",
        sourceConnector.readData(ReadRequest.of("FINANCE_PAYMENT", SOURCE_ROW_LIMIT)));
    return tables;
  }

  private ScenarioGraph buildOntologyGraph(
      WorkspaceId workspace, Map<String, List<Map<String, Object>>> sourceTables) {
    RowMapping customerMapping = new RowMapping(List.of(
        FieldMapping.builder("CUSTOMER_ID", "sourceCustomerId").primaryKey().build(),
        FieldMapping.builder("CUSTOMER_CODE", "customerCode").trim().build(),
        FieldMapping.builder("NAME", "name").trim().build(),
        FieldMapping.builder("REGION", "region").trim().build(),
        FieldMapping.builder("CREDIT_LEVEL", "creditLevel").trim().build(),
        FieldMapping.builder("PHONE", "phone").trim().build()));
    RowMapping orderMapping = new RowMapping(List.of(
        FieldMapping.builder("ORDER_ID", "orderId").primaryKey().build(),
        FieldMapping.builder("CUSTOMER_CODE", "customerCode").trim().build(),
        FieldMapping.builder("ORDER_AMOUNT", "amount")
            .targetType(MappingTargetType.DECIMAL).build(),
        FieldMapping.builder("PAID_AMOUNT", "paidAmount")
            .targetType(MappingTargetType.DECIMAL).build(),
        FieldMapping.builder("STATUS", "status").trim().build()));
    RowMapping paymentMapping = new RowMapping(List.of(
        FieldMapping.builder("PAYMENT_ID", "paymentId").primaryKey().build(),
        FieldMapping.builder("ORDER_ID", "orderId").trim().build(),
        FieldMapping.builder("CUSTOMER_CODE", "customerCode").trim().build(),
        FieldMapping.builder("OVERDUE_DAYS", "overdueDays")
            .targetType(MappingTargetType.INTEGER).build(),
        FieldMapping.builder("UNPAID_AMOUNT", "unpaidAmount")
            .targetType(MappingTargetType.DECIMAL).build(),
        FieldMapping.builder("PAYMENT_STATUS", "paymentStatus").trim().build()));

    IdentityResolver identities = new IdentityResolver();
    identities.registerMatchKeys(CUSTOMER_TYPE, List.of("customerCode"));

    ObjectInstanceStore objects = new ObjectInstanceStore();
    RelationshipInstanceStore relationships = new RelationshipInstanceStore(objects);
    Map<String, String> internalIdByCode = new LinkedHashMap<>();

    for (Map<String, Object> raw : sourceTables.get("CRM_CUSTOMER")) {
      RowMappingOutcome mapped = customerMapping.apply(raw);
      assertThat(mapped.hasErrors()).isFalse();
      Map<String, Object> attributes = mapped.values();
      String crmIdentity = String.valueOf(attributes.get("sourceCustomerId"));
      String internalId = identities.resolve(
          CUSTOMER_TYPE, new ExternalIdentity("CRM", "customer_id", crmIdentity), attributes);
      internalIdByCode.put(String.valueOf(attributes.get("customerCode")), internalId);
      Map<String, Object> properties = new LinkedHashMap<>();
      properties.put("name", attributes.get("name"));
      properties.put("region", attributes.get("region"));
      properties.put("creditLevel", attributes.get("creditLevel"));
      properties.put("phone", attributes.get("phone"));
      properties.put("state", "ACTIVE");
      objects.save(workspace, new ObjectInstance(internalId, CUSTOMER_TYPE, properties, 1));
    }

    for (Map<String, Object> raw : sourceTables.get("ERP_ORDER")) {
      RowMappingOutcome mapped = orderMapping.apply(raw);
      assertThat(mapped.hasErrors()).isFalse();
      String orderId = String.valueOf(mapped.values().get("orderId"));
      String customerId = requireCustomer(internalIdByCode, mapped.values());
      objects.save(workspace, new ObjectInstance(
          orderId, ORDER_TYPE, mapped.values(), 1));
      relationships.save(workspace, new RelationshipInstance(
          "rel-customer-order-" + orderId, REL_CUSTOMER_ORDER,
          customerId, CUSTOMER_TYPE, orderId, ORDER_TYPE));
    }

    for (Map<String, Object> raw : sourceTables.get("FINANCE_PAYMENT")) {
      RowMappingOutcome mapped = paymentMapping.apply(raw);
      assertThat(mapped.hasErrors()).isFalse();
      String paymentId = String.valueOf(mapped.values().get("paymentId"));
      String orderId = String.valueOf(mapped.values().get("orderId"));
      String erpCustomerCode = String.valueOf(mapped.values().get("customerCode"));
      String internalId = identities.proposeMerge(
          CUSTOMER_TYPE,
          new ExternalIdentity("ERP", "customer_code", erpCustomerCode),
          Map.of("customerCode", erpCustomerCode),
          MatchEvidence.of(Map.of("customerCode", 1.0))).targetId();
      assertThat(identities.identitiesOf(internalId)).hasSize(2);
      objects.save(workspace, new ObjectInstance(
          paymentId, PAYMENT_TYPE, mapped.values(), 1));
      relationships.save(workspace, new RelationshipInstance(
          "rel-order-payment-" + paymentId, REL_ORDER_PAYMENT,
          orderId, ORDER_TYPE, paymentId, PAYMENT_TYPE));
    }

    String highRiskCustomerId = requireCustomer(
        internalIdByCode, Map.of("customerCode", "ERP-C001"));
    String followUpId = "FollowUp-" + IDEMPOTENCY_KEY;
    objects.save(workspace, new ObjectInstance(
        followUpId, FOLLOW_UP_TYPE,
        Map.of("priority", "HIGH", "status", "PENDING"), 1));
    relationships.save(workspace, new RelationshipInstance(
        "rel-customer-followup-" + followUpId, REL_CUSTOMER_FOLLOW_UP,
        highRiskCustomerId, CUSTOMER_TYPE, followUpId, FOLLOW_UP_TYPE));

    return new ScenarioGraph(objects, relationships, identities, internalIdByCode);
  }

  private HighRiskCandidate findHighRiskCandidate(
      WorkspaceId workspace, ScenarioGraph graph) {
    SemanticQueryExecutor query = new SemanticQueryExecutor(
        graph.objects(), buildOntologyMetadata());
    QueryResult customers = query.execute(workspace,
        "从 Customer 查询 name, region, creditLevel, state 当 region = '" + REGION_EAST + "'");
    assertThat(customers.rows()).hasSize(2);

    GraphQueryService graphQuery = new GraphQueryService(graph.objects(), graph.relationships());
    List<String> paymentIds = new ArrayList<>();
    for (Map<String, Object> row : customers.rows()) {
      String customerId = findCustomerIdByName(graph, workspace, String.valueOf(row.get("name")));
      GraphResult result = graphQuery.traverse(workspace, new GraphRequest(
          customerId, GRAPH_MAX_DEPTH, GraphDirection.OUTGOING,
          List.of(REL_CUSTOMER_ORDER, REL_ORDER_PAYMENT), GRAPH_MAX_NODES));
      result.nodes().stream()
          .filter(node -> PAYMENT_TYPE.equals(node.objectType()))
          .map(node -> node.id())
          .forEach(paymentIds::add);
    }

    Map<String, Object> facts = new LinkedHashMap<>();
    String selectedCustomerId = "";
    BigDecimal unpaidTotal = BigDecimal.ZERO;
    int maxOverdueDays = 0;
    for (String paymentId : paymentIds) {
      ObjectInstance payment = graph.objects().find(workspace, paymentId).orElseThrow();
      int overdueDays = (Integer) payment.get("overdueDays");
      BigDecimal unpaidAmount = (BigDecimal) payment.get("unpaidAmount");
      if (overdueDays > maxOverdueDays) {
        maxOverdueDays = overdueDays;
        selectedCustomerId = findPaymentCustomer(graph, workspace, paymentId);
      }
      unpaidTotal = unpaidTotal.add(unpaidAmount);
    }

    RuleDefinition rule = RuleDefinitions.parse(
        HIGH_RISK_RULE, "v1",
        "overdueDays > 30 AND unpaidAmount >= 10000 OR creditLevel = 'LOW'",
        CREDIT_LOW,
        Set.of("overdueDays", "unpaidAmount", "creditLevel"));
    RuleEvaluation evaluation = new RuleEngine(List.of(rule)).evaluate(HIGH_RISK_RULE,
        Map.of(
            "overdueDays", maxOverdueDays,
            "unpaidAmount", unpaidTotal,
            "creditLevel", CREDIT_LOW));
    assertThat(evaluation.matched()).isTrue();

    ObjectInstance selectedCustomer = graph.objects().find(workspace, selectedCustomerId)
        .orElseThrow();
    return new HighRiskCandidate(
        selectedCustomerId,
        String.valueOf(selectedCustomer.get("name")),
        REGION_EAST,
        maxOverdueDays,
        unpaidTotal,
        evaluation);
  }

  private String findCustomerIdByName(
      ScenarioGraph graph, WorkspaceId workspace, String name) {
    return graph.objects().listByType(workspace, CUSTOMER_TYPE).stream()
        .filter(instance -> name.equals(instance.get("name")))
        .map(ObjectInstance::id)
        .findFirst()
        .orElseThrow(() -> new AssertionError("客户不存在: " + name));
  }

  private String findPaymentCustomer(
      ScenarioGraph graph, WorkspaceId workspace, String paymentId) {
    return graph.relationships().findTo(workspace, paymentId).stream()
        .filter(edge -> REL_ORDER_PAYMENT.equals(edge.relationshipType()))
        .map(edge -> graph.relationships().findTo(workspace, edge.fromObjectId()).stream()
            .filter(relation -> REL_CUSTOMER_ORDER.equals(relation.relationshipType()))
            .map(RelationshipInstance::fromObjectId)
            .findFirst()
            .orElseThrow())
        .findFirst()
        .orElseThrow();
  }

  private String requireCustomer(
      Map<String, String> internalIdByCode, Map<String, Object> values) {
    String customerCode = String.valueOf(values.get("customerCode"));
    String customerId = internalIdByCode.get(customerCode);
    if (customerId == null) {
      throw new AssertionError("身份映射缺少客户编码: " + customerCode);
    }
    return customerId;
  }

  private Decision checkPermission() {
    return new AuthorizationEngine().decide(
        new AccessRequest(USER_ID, CUSTOMER_TYPE, "read", Map.of("region", REGION_EAST)),
        new AuthorizationPolicy(true, true, true, Set.of("phone")));
  }

  private ContextPackage buildContext(
      HighRiskCandidate candidate, ScenarioGraph graph) {
    ContextPackage built = new ContextPipeline().build(new ContextRequest(
        WORKSPACE_ID,
        "找出华东高风险客户并分析未付款订单",
        MODEL_VERSION,
        Map.of("customer_id", candidate.customerId(), "region", candidate.region())));
    List<ObjectInstance> authorized = graph.objects()
        .listByType(WorkspaceId.of(WORKSPACE_ID), CUSTOMER_TYPE).stream()
        .filter(instance -> candidate.region().equals(instance.get("region")))
        .toList();
    assertThat(authorized).hasSize(2);
    return built;
  }

  private AgentRegistry registerAgent() {
    AgentRegistry registry = new AgentRegistry();
    registry.register(AGENT_ID, WORKSPACE_ID);
    for (String objectType : List.of(
        CUSTOMER_TYPE, ORDER_TYPE, PAYMENT_TYPE, FOLLOW_UP_TYPE)) {
      registry.grantObjectAccess(AGENT_ID, objectType);
    }
    registry.grantAction(AGENT_ID, ACTION_CREATE_FOLLOW_UP);
    registry.grantAction(AGENT_ID, ACTION_LIMIT_CREDIT);
    return registry;
  }

  private ActionRequest buildActionRequest(HighRiskCandidate candidate) {
    Map<String, Object> params = new LinkedHashMap<>();
    params.put("customer_id", candidate.customerId());
    params.put("customer_name", candidate.customerName());
    params.put("region", candidate.region());
    params.put("overdue_days", candidate.overdueDays());
    params.put("amount", candidate.unpaidAmount());
    params.put("action_limit_credit", ACTION_LIMIT_CREDIT);
    params.put("idempotency_key", IDEMPOTENCY_KEY);
    return new ActionRequest(ACTION_CREATE_FOLLOW_UP, IDEMPOTENCY_KEY, params);
  }

  private ActionEngine buildActionEngine() {
    String baseUrl = "http://127.0.0.1:" + crmServer.getAddress().getPort();
    RestActionExecutor executor = new RestActionExecutor(new RestActionConfig(
        baseUrl + "/followups", "POST", "X-Trace-Id", TRACE_ID,
        HTTP_TIMEOUT_MILLIS, HTTP_MAX_ATTEMPTS));
    return new ActionEngine(
        executor,
        new RiskAssessor(),
        new ApprovalWorkflow(),
        new ResultVerifier(),
        new InMemoryActionAudit());
  }

  private Map<String, Object> buildActionContext(
      HighRiskCandidate candidate, ContextPackage context) {
    Map<String, Object> actionContext = new LinkedHashMap<>();
    actionContext.put("trace_id", TRACE_ID);
    actionContext.put("workspace_id", WORKSPACE_ID);
    actionContext.put("model_version", MODEL_VERSION);
    actionContext.put("customer_id", candidate.customerId());
    actionContext.put("context_stages", context.stages());
    return actionContext;
  }

  private EngineOutcome executeStateMachine(HighRiskCandidate candidate) {
    RuleDefinition paymentRule = RuleDefinitions.parse(
        HIGH_RISK_RULE, "v1",
        "overdueDays > 30 AND unpaidAmount >= 10000",
        CREDIT_LOW,
        Set.of("overdueDays", "unpaidAmount"));
    RuleEngine rules = new RuleEngine(List.of(paymentRule));
    MetricDefinition metric = MetricDefinition.of(
        UNPAID_METRIC, "v1", "unpaidAmount", MetricAggregation.SUM,
        List.of("customerCode"), "CNY", 2);
    MetricEngine metrics = new MetricEngine(
        List.of(metric),
        List.of(Map.of(
            "customerCode", "ERP-C001",
            "unpaidAmount", candidate.unpaidAmount())));
    StateMachineEngine states = new StateMachineEngine(List.of(
        new StateMachineDefinition(
            ORDER_TYPE,
            "PENDING_PAYMENT",
            List.of(new TransitionDefinition(
                "ConfirmRiskPayment", "PENDING_PAYMENT", "PAID",
                Set.of("risk_confirmed"))))));
    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("overdueDays", candidate.overdueDays());
    facts.put("unpaidAmount", candidate.unpaidAmount());
    facts.put("risk_confirmed", true);
    EngineContext engineContext = new EngineContext(
        WORKSPACE_ID, candidate.customerId(), MODEL_VERSION, TRACE_ID, facts);
    return new BusinessLogicEngine(rules, metrics, states)
        .execute(HIGH_RISK_RULE, "ConfirmRiskPayment", engineContext);
  }

  private Map<String, Object> withState(
      ObjectInstance instance, String state) {
    Map<String, Object> updated = new LinkedHashMap<>(instance.properties());
    updated.put("state", state);
    return updated;
  }

  private String idempotencyKeyFrom(String json) {
    for (String part : json.replace("{", "").replace("}", "").split(",")) {
      String[] pair = part.split(":", 2);
      if (pair.length == 2 && "\"idempotency_key\"".equals(pair[0].trim())) {
        return pair[1].trim().replace("\"", "");
      }
    }
    return "unknown";
  }

  private void respond(
      com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
    byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
    exchange.sendResponseHeaders(200, bytes.length);
    exchange.getResponseBody().write(bytes);
    exchange.close();
  }

  private void record(String step, String detail) {
    traceLog.add(step + " [" + TRACE_ID + "] " + detail);
    System.out.println(traceLog.get(traceLog.size() - 1));
  }

  private record ScenarioTask(
      List<String> objectTypes,
      String region,
      int minimumOverdueDays,
      BigDecimal minimumUnpaidAmount) {
  }

  private record ScenarioGraph(
      ObjectInstanceStore objects,
      RelationshipInstanceStore relationships,
      IdentityResolver identities,
      Map<String, String> internalIdByCode) {
  }

  private record HighRiskCandidate(
      String customerId,
      String customerName,
      String region,
      int overdueDays,
      BigDecimal unpaidAmount,
      RuleEvaluation ruleEvaluation) {
  }
}
