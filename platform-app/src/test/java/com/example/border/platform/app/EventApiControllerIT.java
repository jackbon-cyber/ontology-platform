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
 * 事件定义与发布端点的真实 HTTP 验收。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EventApiControllerIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  private final String workspace = "ws-event-" + UUID.randomUUID();

  private String url(String path) {
    return "http://127.0.0.1:" + port + "/api/model" + path + "?workspace=" + workspace;
  }

  private ResponseEntity<Map> createEvent(String id, Map<String, String> schema) {
    return restTemplate.postForEntity(url("/events"), Map.of(
        "id", id,
        "name", id,
        "triggerObjectType", "Order",
        "payloadSchema", schema), Map.class);
  }

  @Test
  @DisplayName("创建事件后可在列表中查到")
  void createsEvent() {
    ResponseEntity<Map> response = createEvent("order_paid", Map.of("orderId", "string"));
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<List> list = restTemplate.getForEntity(url("/events"), List.class);
    assertThat(list.getBody()).extracting(item -> ((Map<?, ?>) item).get("id"))
        .contains("order_paid");
  }

  @Test
  @DisplayName("重复创建同名事件返回 409")
  void rejectsDuplicateEvent() {
    createEvent("order_paid", Map.of("orderId", "string"));
    ResponseEntity<Map> second = createEvent("order_paid", Map.of("orderId", "string"));

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
  }

  @Test
  @DisplayName("编辑事件载荷后再次查询包含新字段")
  void updatesPayloadSchema() {
    createEvent("order_paid", Map.of("orderId", "string"));

    ResponseEntity<Map> response = restTemplate.exchange(
        url("/events/order_paid/payload"), HttpMethod.PUT,
        new HttpEntity<>(Map.of("paidAmount", "decimal")), Map.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<Map> detail = restTemplate.getForEntity(url("/events/order_paid"), Map.class);
    Map<?, ?> schema = (Map<?, ?>) detail.getBody().get("payloadSchema");
    assertThat(schema.keySet().toString()).contains("orderId").contains("paidAmount");
  }

  @Test
  @DisplayName("触发对象类型不存在时返回 400")
  void rejectsUnknownTriggerObjectType() {
    ResponseEntity<Map> response = restTemplate.postForEntity(url("/events"), Map.of(
        "id", "invoice_created",
        "name", "发票创建",
        "triggerObjectType", "Invoice",
        "payloadSchema", Map.of()), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(String.valueOf(response.getBody().get("message"))).contains("Invoice");
  }

  @Test
  @DisplayName("发布事件后可按事件名查询到记录")
  void publishesEvent() {
    createEvent("order_paid", Map.of("orderId", "string"));

    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/events/order_paid/publish"), Map.of("orderId", "order-1"), Map.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<List> list = restTemplate.getForEntity(
        url("/events/order_paid/publications"), List.class);
    assertThat(list.getBody()).hasSize(1);
    assertThat(((Map<?, ?>) list.getBody().get(0)).get("payload"))
        .isEqualTo(Map.of("orderId", "order-1"));
  }

  @Test
  @DisplayName("发布未定义的事件返回 400")
  void rejectsPublishingUndefinedEvent() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/events/not_defined/publish"), Map.of(), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }
}
