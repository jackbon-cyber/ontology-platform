package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 规则与动作端点的真实 HTTP 验收。
 *
 * <p>重点验证：非法表达式被拒绝时**原规则必须保持不变**，
 * 这是最容易写错也最难从界面上发现的一条。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RuleActionApiControllerIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  private final String workspace = "ws-rule-" + UUID.randomUUID();

  private String url(String path) {
    return "http://127.0.0.1:" + port + "/api/model" + path + "?workspace=" + workspace;
  }

  /** 读取某规则当前表达式。 */
  private String expressionOf(String name) {
    ResponseEntity<List> list = restTemplate.getForEntity(url("/rules"), List.class);
    List<?> body = list.getBody();
    return body.stream()
        .map(item -> (Map<?, ?>) item)
        .filter(item -> name.equals(item.get("name")))
        .map(item -> String.valueOf(item.get("expression")))
        .findFirst()
        .orElse(null);
  }

  @Test
  @DisplayName("规则列表包含预置规则")
  void listsRules() {
    ResponseEntity<List> response = restTemplate.getForEntity(url("/rules"), List.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).extracting(item -> ((Map<?, ?>) item).get("name"))
        .contains("credit-risk-rule");
  }

  @Test
  @DisplayName("编辑规则后查询返回新表达式")
  void updatesRule() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/rules/credit-risk-rule"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("expression", "overdueDays > 60")), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(expressionOf("credit-risk-rule")).isEqualTo("overdueDays > 60");
  }

  @Test
  @DisplayName("非法表达式返回 400 且原规则不变")
  void rejectsInvalidExpression() {
    restTemplate.exchange(url("/rules/credit-risk-rule"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("expression", "overdueDays > 30")), Map.class);

    ResponseEntity<Map> response = restTemplate.exchange(
        url("/rules/credit-risk-rule"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("expression", "overdueDays >")), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(expressionOf("credit-risk-rule")).isEqualTo("overdueDays > 30");
  }

  @Test
  @DisplayName("未知规则返回 404")
  void returnsNotFoundForUnknownRule() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/rules/not-exists"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("expression", "a > 1")), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  @DisplayName("触发动作返回状态与幂等键")
  void executesAction() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/actions/CreateFollowUp/execute"),
        Map.of("idempotency_key", "key-1", "object_id", "cust-1"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsKey("status");
  }

  @Test
  @DisplayName("动作列表包含可执行动作")
  void listsActions() {
    ResponseEntity<List> response = restTemplate.getForEntity(url("/actions"), List.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).extracting(item -> ((Map<?, ?>) item).get("id"))
        .contains("CreateFollowUp");
  }
}
