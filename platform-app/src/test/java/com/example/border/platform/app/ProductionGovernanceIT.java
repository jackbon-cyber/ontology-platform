package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.app.runtime.ProductionOntologyStore;
import com.example.border.platform.app.security.PersistentIdempotencyGate;
import com.example.border.platform.app.security.ProductionAuthorizationPolicy;
import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** 生产路径鉴权、幂等、回读与审计链治理测试。 */
class ProductionGovernanceIT {

  @TempDir
  Path tempDir;

  @Test
  @DisplayName("全端点统一鉴权：无令牌与伪造角色头均被拒绝并记录审计")
  void rejectsRequestsWithoutSignedTokenAndRecordsAudit() {
    AppendOnlyAuditStore audit = new AppendOnlyAuditStore();
    ProductionAuthorizationPolicy policy = new ProductionAuthorizationPolicy("unit-test-key");
    var interceptor = new com.example.border.platform.app.security.ProductionAuthorizationInterceptor(
        policy, audit);
    assertThat(interceptor.preHandle(requestOf("POST", "/api/context/build", null, null),
        new MockHttpServletResponse(), new Object())).isFalse();
    assertThat(interceptor.preHandle(requestOf("POST", "/api/actions/execute", "editor", "tenant-a"),
        new MockHttpServletResponse(), new Object())).isFalse();
    MockHttpServletRequest forged = requestOf("POST", "/api/mcp/call", null, null);
    forged.addHeader("X-Actor-Role", "ADMIN");
    assertThat(interceptor.preHandle(forged, new MockHttpServletResponse(), new Object())).isFalse();
    String token = policy.issue("operator-1", "order_operator", "tenant-a");
    MockHttpServletRequest authorized = requestOf("POST", "/api/actions/execute", null, null);
    authorized.addHeader(
        com.example.border.platform.app.security.ProductionAuthorizationInterceptor.TOKEN_HEADER,
        token);
    assertThat(interceptor.preHandle(authorized, new MockHttpServletResponse(), new Object())).isTrue();
    assertThat(audit.all()).hasSizeGreaterThanOrEqualTo(4);
    assertThat(audit.verifyChain()).isTrue();
  }

  @Test
  @DisplayName("相同幂等键重复执行只生效一次，真实回读验证业务状态")
  void enforcesIdempotencyAndRealReadback() {
    String url = "jdbc:h2:file:" + tempDir.resolve("governance-db") + ";DB_CLOSE_DELAY=0";
    try (ProductionOntologyStore store = new ProductionOntologyStore(url, "sa", "")) {
      PersistentIdempotencyGate gate = new PersistentIdempotencyGate(store, "default");
      ActionRequest request = new ActionRequest("resolveOrderException", "idem-2001",
          Map.of("order_code", "ORD-2001", "ticket_code", "TKT-2001", "resolution_note", "已核对"));
      assertThat(gate.claim(request)).isTrue();
      assertThat(gate.claim(request)).isFalse();
      assertThat(gate.statusOf("idem-2001")).contains("PENDING");
      gate.markSucceeded("idem-2001");
      assertThat(gate.statusOf("idem-2001")).contains("SUCCEEDED");
      store.saveObject("default", "ws-a", "ORD-2001",
          new com.example.border.platform.runtime.instance.ObjectInstance("order-ORD-2001",
              "oe_order", Map.of("order_code", "ORD-2001", "status", "RESOLVED"), 1));
      var verifier = new com.example.border.platform.app.runtime.OrderExceptionResultVerifier(
          store, "default", "ws-a");
      assertThat(verifier.verify(new com.example.border.platform.action.ActionResult(
          Map.of("order_code", "ORD-2001")))).isTrue();
      assertThat(verifier.verify(new com.example.border.platform.action.ActionResult(
          Map.of("order_code", "ORD-MISSING")))).isFalse();
    }
  }

  @Test
  @DisplayName("审计哈希链使用 SHA-256 且对历史内容篡改可检出")
  void detectsAuditTamperingWithSha256Chain() throws Exception {
    AppendOnlyAuditStore audit = new AppendOnlyAuditStore();
    String first = audit.append("POST /api/actions/execute", "operator-1");
    String second = audit.append("POST /api/actions/execute", "operator-2");
    assertThat(audit.verifyChain()).isTrue();
    assertThat(audit.find(first).previousHash()).isEmpty();
    assertThat(audit.find(second).previousHash()).hasSize(64);
    var entry = audit.find(first);
    java.lang.reflect.Field field = AppendOnlyAuditStore.class.getDeclaredField("entries");
    field.setAccessible(true);
    @SuppressWarnings("unchecked")
    Map<String, com.example.border.platform.security.audit.AuditEntry> internal =
        (Map<String, com.example.border.platform.security.audit.AuditEntry>) field.get(audit);
    internal.put(first, new com.example.border.platform.security.audit.AuditEntry(
        first, entry.action(), "attacker", entry.timestamp(), entry.previousHash()));
    assertThat(audit.verifyChain()).isFalse();
  }

  @Test
  @DisplayName("订单异常 YAML 严格加载且图遍历深度上限生效")
  void loadsYamlAndEnforcesGraphLimits() {
    assertThat(new com.example.border.ontology.loader.OntologyLoader()
        .load(Path.of("src/main/resources/ontology/order-exception"))
        .actionTypes()).containsKey("resolveOrderException");
    var graph = new com.example.border.platform.app.runtime.OrderExceptionGraphQueryService(null);
    org.assertj.core.api.Assertions.assertThatThrownBy(
        () -> graph.traverse("default", "ws-a", "order-1", 99, 20))
        .isInstanceOf(com.example.border.platform.app.runtime.OrderExceptionGraphQueryService
            .LimitExceededException.class);
  }

  /** 构造测试请求。 */
  private static MockHttpServletRequest requestOf(
      String method, String uri, String role, String tenant) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setMethod(method);
    request.setRequestURI(uri);
    if (role != null) {
      request.addHeader("X-Actor-Role", role);
    }
    if (tenant != null) {
      request.addHeader("X-Tenant", tenant);
    }
    return request;
  }
}
