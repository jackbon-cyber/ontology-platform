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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Studio 模型端点的真实 HTTP 验收。
 *
 * <p>真实启动内嵌容器并用 HTTP 调用，验证前端依赖的四个端点契约：
 * 列表、详情、校验、发布预览，以及发布后差异归零。
 *
 * <p>每个用例使用独立 Workspace：控制器按 Workspace 保存草稿，
 * 共享上下文时若沿用同一 Workspace，用例之间会互相污染。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ModelApiControllerIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  /** 每个用例唯一的 Workspace，保证互不影响。 */
  private final String workspace = "ws-it-" + UUID.randomUUID();

  private String base() {
    return "http://127.0.0.1:" + port + "/api/model";
  }

  private String url(String path) {
    return base() + path + "?workspace=" + workspace;
  }

  @Test
  @DisplayName("左栏：列出对象类型")
  void listsObjectTypes() {
    ResponseEntity<List<Map<String, String>>> response = restTemplate.exchange(
        url("/object-types"), HttpMethod.GET, null,
        new ParameterizedTypeReference<>() {
        });

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).extracting(item -> item.get("id"))
        .contains("Customer", "Order");
    assertThat(response.getBody()).extracting(item -> item.get("name"))
        .contains("客户", "订单");
  }

  @Test
  @DisplayName("中栏：按标识聚焦对象，未知标识返回空")
  void focusesObjectType() {
    ResponseEntity<Map> found =
        restTemplate.getForEntity(url("/object-types/Customer"), Map.class);
    assertThat(found.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(found.getBody()).containsEntry("id", "Customer");
    assertThat(found.getBody()).containsEntry("name", "客户");
    assertThat((List<?>) found.getBody().get("properties")).hasSize(2);

    ResponseEntity<Map> missing =
        restTemplate.getForEntity(url("/object-types/Unknown"), Map.class);
    assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(missing.getBody()).isNull();
  }

  @Test
  @DisplayName("右栏：种子模型无校验错误")
  void validatesSeedModel() {
    ResponseEntity<List> response = restTemplate.getForEntity(url("/validation"), List.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEmpty();
  }

  @Test
  @DisplayName("右栏：空属性对象类型会被校验拦下")
  void reportsEmptyObjectType() {
    restTemplate.postForEntity(
        url("/object-types/FollowUp/properties"),
        Map.of("properties", Map.of()), Map.class);

    ResponseEntity<List> response = restTemplate.getForEntity(url("/validation"), List.class);

    assertThat(response.getBody()).extracting(item -> ((Map<?, ?>) item).get("path"))
        .contains("FollowUp");
  }

  @Test
  @DisplayName("右栏：发布预览返回变更与影响清单")
  void previewsPublish() {
    restTemplate.postForEntity(
        url("/object-types/Customer/properties"),
        Map.of("properties", Map.of("name", "string", "creditLevel", "integer",
            "vipLevel", "string")),
        Map.class);

    ResponseEntity<Map> response =
        restTemplate.getForEntity(url("/publish-preview"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    List<?> changes = (List<?>) response.getBody().get("changes");
    assertThat(changes.stream().map(item -> String.valueOf(((Map<?, ?>) item).get("path"))).toList())
        .contains("Customer.vipLevel", "Customer.creditLevel");
    // creditLevel 类型变化被依赖图捕获，因此规则出现在影响清单里。
    List<?> impacts = (List<?>) response.getBody().get("impacts");
    assertThat(impacts.stream().map(item -> String.valueOf(((Map<?, ?>) item).get("name"))).toList())
        .contains("credit-risk-rule");
  }

  @Test
  @DisplayName("发布后预览为空，且版本号可读")
  void publishesAndClearsPreview() {
    ResponseEntity<Map> published = restTemplate.postForEntity(
        url("/publish"), new HttpEntity<>(Map.of()), Map.class);

    assertThat(published.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(String.valueOf(published.getBody().get("version"))).startsWith("v");

    ResponseEntity<Map> preview = restTemplate.getForEntity(url("/publish-preview"), Map.class);
    assertThat((List<?>) preview.getBody().get("changes")).isEmpty();
  }
}
