package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * 写操作 RBAC 权限的真实 HTTP 验收。
 *
 * <p>重点：无权限时必须是 403、响应体不泄露资源细节、且**数据未被修改**。
 * 只断言状态码会漏掉「返回 403 但其实已经写进去了」这类错误。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WriteAuthorizationIT {

  /** 只读角色。 */
  private static final String VIEWER = "viewer";

  /** 可写角色。 */
  private static final String EDITOR = "editor";

  @LocalServerPort
  private int port;

  /**
   * 本类专用客户端，刻意不注入共享的 {@code TestRestTemplate}。
   *
   * <p>为什么：Spring 上下文在测试类之间复用，共享模板上注册的拦截器会残留，
   * 把本类显式设置的 viewer / 匿名身份覆盖成 editor，导致「单独跑通过、全量跑失败」。
   */
  private final TestRestTemplate restTemplate = new TestRestTemplate();

  private final String workspace = "ws-auth-" + UUID.randomUUID();

  private String url(String path) {
    return "http://127.0.0.1:" + port + "/api/model" + path + "?workspace=" + workspace;
  }

  /** 带角色头的请求头。 */
  private HttpHeaders headers(String role) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("X-Actor-Id", "user-" + role);
    headers.set("X-Actor-Role", role);
    return headers;
  }

  /** 读取属性名列表。 */
  private List<String> propertyNames() {
    Map body = restTemplate.getForEntity(url("/object-types/Customer"), Map.class).getBody();
    List<?> properties = (List<?>) body.get("properties");
    return properties.stream()
        .map(item -> String.valueOf(((Map<?, ?>) item).get("name")))
        .toList();
  }

  @Test
  @DisplayName("只读角色删除属性返回 403 且属性仍在")
  void viewerCannotDeleteProperty() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/name"), HttpMethod.DELETE,
        new HttpEntity<>(headers(VIEWER)), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(propertyNames()).contains("name");
  }

  @Test
  @DisplayName("403 响应体不包含资源内部细节")
  void forbiddenResponseHidesDetails() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/name"), HttpMethod.DELETE,
        new HttpEntity<>(headers(VIEWER)), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    String body = String.valueOf(response.getBody());
    assertThat(body).doesNotContain("creditLevel").doesNotContain("dependents");
  }

  @Test
  @DisplayName("可写角色可以删除未被引用的属性")
  void editorCanDeleteProperty() {
    restTemplate.postForEntity(url("/object-types/Customer/properties"),
        new HttpEntity<>(Map.of("name", "tempField", "type", "string"), headers(EDITOR)), Map.class);

    ResponseEntity<Void> response = restTemplate.exchange(
        url("/object-types/Customer/properties/tempField"), HttpMethod.DELETE,
        new HttpEntity<>(headers(EDITOR)), Void.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(propertyNames()).doesNotContain("tempField");
  }

  @Test
  @DisplayName("只读角色可以读，但不能写")
  void viewerCanRead() {
    ResponseEntity<Map> read = restTemplate.exchange(
        url("/object-types/Customer"), HttpMethod.GET,
        new HttpEntity<>(headers(VIEWER)), Map.class);
    assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<Map> write = restTemplate.exchange(
        url("/object-types/Customer/properties"), HttpMethod.POST,
        new HttpEntity<>(Map.of("name", "x", "type", "string"), headers(VIEWER)), Map.class);
    assertThat(write.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
  }

  @Test
  @DisplayName("无身份的写请求被拒绝")
  void anonymousCannotWrite() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/name"), HttpMethod.DELETE,
        HttpEntity.EMPTY, Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(propertyNames()).contains("name");
  }
}
