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
 * 属性编辑端点的真实 HTTP 验收。
 *
 * <p>覆盖新增、改类型、删除，以及「删除被引用属性必须 409 且属性仍在」。
 * 每个用例用独立 Workspace，避免共享上下文互相污染。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PropertyApiControllerIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  private final String workspace = "ws-prop-" + UUID.randomUUID();

  private String url(String path) {
    return "http://127.0.0.1:" + port + "/api/model" + path + "?workspace=" + workspace;
  }

  /** 取对象类型详情中的属性名列表。 */
  private List<String> propertyNames() {
    Map body = restTemplate.getForEntity(url("/object-types/Customer"), Map.class).getBody();
    List<?> properties = (List<?>) body.get("properties");
    return properties.stream()
        .map(item -> String.valueOf(((Map<?, ?>) item).get("name")))
        .toList();
  }

  /** 取某属性当前的类型。 */
  private String propertyType(String name) {
    Map body = restTemplate.getForEntity(url("/object-types/Customer"), Map.class).getBody();
    List<?> properties = (List<?>) body.get("properties");
    return properties.stream()
        .filter(item -> name.equals(((Map<?, ?>) item).get("name")))
        .map(item -> String.valueOf(((Map<?, ?>) item).get("type")))
        .findFirst()
        .orElse(null);
  }

  @Test
  @DisplayName("新增属性后出现在对象详情中")
  void addsProperty() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/object-types/Customer/properties"),
        Map.of("name", "vipLevel", "type", "string"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(propertyNames()).contains("vipLevel");
  }

  @Test
  @DisplayName("修改属性类型后详情反映新类型")
  void updatesPropertyType() {
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/creditLevel"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("type", "integer")), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(propertyType("creditLevel")).isEqualTo("integer");
  }

  @Test
  @DisplayName("删除未被引用的属性成功")
  void deletesUnusedProperty() {
    restTemplate.postForEntity(url("/object-types/Customer/properties"),
        Map.of("name", "temporary", "type", "string"), Map.class);

    ResponseEntity<Void> response = restTemplate.exchange(
        url("/object-types/Customer/properties/temporary"), HttpMethod.DELETE, null, Void.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(propertyNames()).doesNotContain("temporary");
  }

  @Test
  @DisplayName("删除被规则引用的属性返回 409 且属性仍在")
  void rejectsDeletingReferencedProperty() {
    // creditLevel 被依赖图里的 credit-risk-rule 引用。
    ResponseEntity<Map> response = restTemplate.exchange(
        url("/object-types/Customer/properties/creditLevel"), HttpMethod.DELETE, null, Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(String.valueOf(response.getBody().get("message"))).contains("credit-risk-rule");
    assertThat(propertyNames()).contains("creditLevel");
  }

  @Test
  @DisplayName("新增属性缺少名称返回 400")
  void rejectsPropertyWithoutName() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/object-types/Customer/properties"), Map.of("type", "string"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }
}
