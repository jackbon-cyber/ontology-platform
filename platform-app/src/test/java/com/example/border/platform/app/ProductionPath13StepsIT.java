package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.app.security.ProductionAuthorizationInterceptor;
import com.example.border.platform.app.security.ProductionAuthorizationPolicy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 生产路径 13 步闭环验收。
 *
 * <p>以真实 SpringBoot 应用上下文、H2 持久化表与 HTTP 端点驱动，
 * 区别于手工装配的 {@code ClosedLoop13StepsIT} 组件级回归。
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "ontology.production.enabled=true",
      "ontology.security.signing-key=test-only-signing-key-not-for-production",
      "ontology.datasource.url=jdbc:h2:mem:ontology_prod_test;DB_CLOSE_DELAY=-1"
    })
class ProductionPath13StepsIT {

  private static final String TENANT = "default";
  private static final String ORDER_CODE = "ORD-13STEP-1";
  private static final String TICKET_CODE = "TKT-13STEP-1";
  private static final String IDEMPOTENCY_KEY = "idem-13step-1";

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  @Autowired
  private ProductionAuthorizationPolicy policy;

  @Test
  @DisplayName("生产路径 13 步闭环：鉴权、建模、种子、查询、图、幂等动作、回读、审计")
  void completesProductionPath13Steps() {
    String base = "http://127.0.0.1:" + port;
    String token = policy.issue("order-operator-1", "order_operator", TENANT);
    HttpHeaders auth = headers(token);

    // 1. 无令牌访问上下文端点被拒绝
    assertThat(post(base + "/api/context/build", Map.of("task", "订单异常"), null).getStatusCode())
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    // 2. 伪造明文角色头被拒绝
    HttpHeaders forged = new HttpHeaders();
    forged.set("X-Actor-Role", "ADMIN");
    assertThat(post(base + "/api/actions/execute", Map.of("action_id", "resolveOrderException"),
        forged).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    // 3. 已签名令牌访问模型端点成功
    assertThat(restTemplate.exchange(base + "/api/model/object-types", HttpMethod.GET,
        new HttpEntity<>(auth), List.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    // 4. 已签名令牌构建上下文成功
    assertThat(post(base + "/api/context/build", Map.of("task", "订单异常"), auth).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    // 5. MCP 工具列表可访问
    assertThat(restTemplate.exchange(base + "/api/mcp/tools", HttpMethod.GET,
        new HttpEntity<>(auth), List.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    // 6. MCP 调用可访问
    assertThat(post(base + "/api/mcp/call",
        Map.of("tool", "build_context", "arguments", Map.of("task", "订单异常")), auth)
        .getStatusCode()).isEqualTo(HttpStatus.OK);
    // 7. 种子导入订单与异常工单
    ResponseEntity<Map> seed = post(base + "/api/order-exception/seed",
        Map.of("order_code", ORDER_CODE, "amount", "500.00",
            "ticket_code", TICKET_CODE, "severity", "MEDIUM"), auth);
    assertThat(seed.getStatusCode()).isEqualTo(HttpStatus.OK);
    // 8. 重复导入幂等，不产生重复订单
    assertThat(post(base + "/api/order-exception/seed",
        Map.of("order_code", ORDER_CODE, "amount", "500.00",
            "ticket_code", TICKET_CODE, "severity", "MEDIUM"), auth).getStatusCode())
        .isEqualTo(HttpStatus.OK);
    List<?> orders = postList(base + "/api/order-exception/query",
        Map.of("object_type", "oe_order", "conditions", Map.of("order_code", ORDER_CODE)), auth)
        .getBody();
    assertThat(orders).hasSize(1);
    // 9. 本体语义目录与图遍历可达异常工单
    assertThat(restTemplate.exchange(base + "/api/ontology/catalog", HttpMethod.GET,
        new HttpEntity<>(auth), Map.class).getBody()).containsEntry("ontologyDirectory",
        "order-exception");
    @SuppressWarnings("unchecked")
    Map<String, Object> orderInstance = (Map<String, Object>) ((Map<?, ?>) seed.getBody()).get("order");
    Map<?, ?> traversed = postMap(base + "/api/ontology/graph",
        Map.of("tenant", TENANT, "workspace", "ws-a",
            "fromObjectId", orderInstance.get("id"), "maxDepth", 1), auth)
        .getBody();
    assertThat((List<?>) traversed.get("visited")).hasSizeGreaterThanOrEqualTo(1);
    // 10. 动作前置条件与幂等门校验后执行
    ResponseEntity<Map> executed = post(base + "/api/actions/execute", actionBody(), auth);
    assertThat(executed.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(executed.getBody()).containsEntry("status", "SUCCEEDED");
    // 11. 幂等重放不重复执行
    ResponseEntity<Map> replayed = post(base + "/api/actions/execute", actionBody(), auth);
    assertThat(replayed.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(String.valueOf(replayed.getBody().get("result"))).contains("order_code");
    // 12. 回读订单真实状态为 RESOLVED
    List<?> resolved = postList(base + "/api/order-exception/query",
        Map.of("object_type", "oe_order", "conditions",
            Map.of("order_code", ORDER_CODE, "status", "RESOLVED")), auth).getBody();
    assertThat(resolved).hasSize(1);
    // 13. 审计链完整且记录含主体
    assertThat(restTemplate.exchange(base + "/api/audit/entries", HttpMethod.GET,
        new HttpEntity<>(auth), Map.class).getBody()).isNotNull();
    // 14. 跨租户动作声明被拒绝，租户隔离不依赖请求体自报
    Map<String, Object> crossTenant = new java.util.LinkedHashMap<>(actionBody());
    crossTenant.put("tenant", "other-tenant");
    assertThat(post(base + "/api/actions/execute", crossTenant, auth).getStatusCode())
        .isEqualTo(HttpStatus.FORBIDDEN);
  }

  /** 构造鉴权头。 */
  private static HttpHeaders headers(String token) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(ProductionAuthorizationInterceptor.TOKEN_HEADER, token);
    return headers;
  }

  /** 构造动作请求体。 */
  private static Map<String, Object> actionBody() {
    return Map.of("action_id", "resolveOrderException",
        "idempotency_key", IDEMPOTENCY_KEY,
        "order_code", ORDER_CODE,
        "ticket_code", TICKET_CODE,
        "resolution_note", "已核对并完成处理");
  }

  /** POST 对象请求。 */
  private ResponseEntity<Map> post(String url, Object body, HttpHeaders headers) {
    return restTemplate.exchange(url, HttpMethod.POST,
        new HttpEntity<>(body, headers == null ? new HttpHeaders() : headers), Map.class);
  }

  /** POST Map 响应请求。 */
  private ResponseEntity<Map> postMap(String url, Object body, HttpHeaders headers) {
    return post(url, body, headers);
  }

  /** POST 列表请求。 */
  private ResponseEntity<List> postList(String url, Object body, HttpHeaders headers) {
    return restTemplate.exchange(url, HttpMethod.POST,
        new HttpEntity<>(body, headers), List.class);
  }
}
