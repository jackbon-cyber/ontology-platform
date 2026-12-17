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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 写操作审计验收（5.3）。
 *
 * <p>审计串行执行：Spring 测试上下文共享同一个审计存储，
 * 因此断言只看「本次操作是否新增了一条以本次路径为目标的记录」，
 * 不假设全量条目数。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuditTrailIT {

  @LocalServerPort
  private int port;

  /** 独立客户端：避免其他测试类注册的拦截器注入身份。 */
  private final TestRestTemplate restTemplate = new TestRestTemplate();

  private final String workspace = "ws-audit-" + UUID.randomUUID();

  private String url(String path) {
    return "http://127.0.0.1:" + port + "/api/model" + path + "?workspace=" + workspace;
  }

  /** 读取审计条目。 */
  @SuppressWarnings("unchecked")
  private Map<String, Object> audit() {
    return restTemplate.getForEntity(
        "http://127.0.0.1:" + port + "/api/audit/entries", Map.class).getBody();
  }

  /** 带角色的请求头。 */
  private HttpHeaders headers(String role) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Actor-Id", "auditor");
    headers.set("X-Actor-Role", role);
    return headers;
  }

  @Test
  @DisplayName("允许的写操作写入审计：含主体、动作与目标")
  @SuppressWarnings("unchecked")
  void recordsAllowedWrite() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties"),
        HttpMethod.POST,
        new HttpEntity<>(Map.of("name", "auditedField", "type", "string"), headers("editor")),
        Map.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    Map<String, Object> entries = audit();
    List<Map<String, Object>> items = (List<Map<String, Object>>) entries.get("entries");
    assertThat(items)
        .anySatisfy(item -> {
          assertThat(String.valueOf(item.get("action")))
              .contains("POST")
              .contains("/api/model/object-types/Customer/properties");
          assertThat(String.valueOf(item.get("operator"))).isEqualTo("auditor");
          assertThat(item.get("id")).isNotNull();
          assertThat(item.get("timestamp")).isNotNull();
        });
  }

  @Test
  @DisplayName("被拒绝的写操作不写入审计")
  @SuppressWarnings("unchecked")
  void doesNotRecordRejectedWrite() {
    int before = ((List<Map<String, Object>>) audit().get("entries")).size();

    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/rejectedField"),
        HttpMethod.DELETE,
        new HttpEntity<>(headers("viewer")),
        Map.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

    int after = ((List<Map<String, Object>>) audit().get("entries")).size();
    assertThat(after).as("被拒绝的请求不应改变任何数据，也不应记成已执行").isEqualTo(before);
  }

  @Test
  @DisplayName("读操作不写入审计")
  @SuppressWarnings("unchecked")
  void doesNotRecordReads() {
    int before = ((List<Map<String, Object>>) audit().get("entries")).size();

    restTemplate.getForEntity(url("/object-types"), List.class);

    int after = ((List<Map<String, Object>>) audit().get("entries")).size();
    assertThat(after).isEqualTo(before);
  }

  @Test
  @DisplayName("哈希链保持完整")
  void chainRemainsIntact() {
    restTemplate.exchange(
        url("/object-types/Customer/properties"),
        HttpMethod.POST,
        new HttpEntity<>(Map.of("name", "chainField", "type", "string"), headers("editor")),
        Map.class);

    assertThat(audit().get("chainIntact")).isEqualTo(true);
  }
}
