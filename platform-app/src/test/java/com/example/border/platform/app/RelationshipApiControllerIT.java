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
 * 关系类型与关系实例端点的真实 HTTP 验收。
 *
 * <p>覆盖：创建、列表、端点对象类型必须存在、反向关系名冲突、删除，
 * 以及关系实例的录入与按端点查询。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RelationshipApiControllerIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  private final String workspace = "ws-rel-" + UUID.randomUUID();

  private String url(String path) {
    // 路径可能已带查询串（如 ?objectId=），此时必须用 & 连接。
    String separator = path.contains("?") ? "&" : "?";
    return "http://127.0.0.1:" + port + "/api/model" + path + separator + "workspace=" + workspace;
  }

  /** 创建一个合法关系类型。 */
  private ResponseEntity<Map> createRelationshipType(String id, String reverseName) {
    return restTemplate.postForEntity(url("/relationship-types"), Map.of(
        "id", id,
        "sourceObjectType", "Customer",
        "targetObjectType", "Order",
        "cardinality", "ONE_TO_MANY",
        "reverseName", reverseName), Map.class);
  }

  @Test
  @DisplayName("创建关系类型后可在列表中查到")
  void createsRelationshipType() {
    ResponseEntity<Map> response = createRelationshipType("customer_owns_order", "order_of_customer");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<List> list = restTemplate.getForEntity(url("/relationship-types"), List.class);
    assertThat(list.getBody()).extracting(item -> ((Map<?, ?>) item).get("id"))
        .contains("customer_owns_order");
  }

  @Test
  @DisplayName("端对象类型不存在时返回 400 并指出缺失标识")
  void rejectsUnknownEndpoint() {
    ResponseEntity<Map> response = restTemplate.postForEntity(url("/relationship-types"), Map.of(
        "id", "customer_has_invoice",
        "sourceObjectType", "Customer",
        "targetObjectType", "Invoice",
        "cardinality", "ONE_TO_MANY",
        "reverseName", "invoice_of_customer"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(String.valueOf(response.getBody().get("message"))).contains("Invoice");
  }

  @Test
  @DisplayName("同一源对象上反向关系名冲突返回 409")
  void rejectsDuplicateReverseName() {
    createRelationshipType("customer_owns_order", "shared_reverse");
    ResponseEntity<Map> second = createRelationshipType("customer_owns_payment", "shared_reverse");

    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
  }

  @Test
  @DisplayName("删除关系类型后列表不再包含")
  void deletesRelationshipType() {
    createRelationshipType("customer_owns_order", "order_of_customer");

    ResponseEntity<Void> response = restTemplate.exchange(
        url("/relationship-types/customer_owns_order"), HttpMethod.DELETE, null, Void.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<List> list = restTemplate.getForEntity(url("/relationship-types"), List.class);
    assertThat(list.getBody()).extracting(item -> ((Map<?, ?>) item).get("id"))
        .doesNotContain("customer_owns_order");
  }

  @Test
  @DisplayName("端点对象不存在时录入关系实例返回 400")
  void rejectsDanglingRelationshipInstance() {
    createRelationshipType("customer_owns_order", "order_of_customer");

    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/relationship-instances"), Map.of(
            "id", "rel-1",
            "relationshipType", "customer_owns_order",
            "fromObjectId", "cust-missing",
            "fromObjectType", "Customer",
            "toObjectId", "order-missing",
            "toObjectType", "Order"), Map.class);

    // 端点对象尚未在实例库中存在 -> 400（存储层拒绝悬空边）。
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(String.valueOf(response.getBody().get("message"))).contains("cust-missing");
  }

  @Test
  @DisplayName("端点对象存在时可录入关系实例并按端点查回")
  void createsRelationshipInstanceBetweenExistingObjects() {
    createRelationshipType("customer_owns_order", "order_of_customer");

    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/relationship-instances"), Map.of(
            "id", "rel-ok",
            "relationshipType", "customer_owns_order",
            "fromObjectId", "cust-1",
            "fromObjectType", "Customer",
            "toObjectId", "order-1",
            "toObjectType", "Order"), Map.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

    ResponseEntity<List> from = restTemplate.getForEntity(
        url("/relationship-instances?objectId=cust-1"), List.class);
    assertThat(from.getBody()).extracting(item -> ((Map<?, ?>) item).get("id"))
        .contains("rel-ok");
  }

  @Test
  @DisplayName("关系类型未定义时录入实例返回 400")
  void rejectsInstanceWithUnknownType() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        url("/relationship-instances"), Map.of(
            "id", "rel-2",
            "relationshipType", "not_defined",
            "fromObjectId", "cust-1",
            "fromObjectType", "Customer",
            "toObjectId", "order-1",
            "toObjectType", "Order"), Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }

  @Test
  @DisplayName("按对象查询关系实例")
  void listsInstancesByEndpoint() {
    ResponseEntity<List> response = restTemplate.getForEntity(
        url("/relationship-instances?objectId=cust-1"), List.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEmpty();
  }

  @Test
  @DisplayName("关系类型详情返回反向名")
  void returnsReverseName() {
    createRelationshipType("customer_owns_order", "order_of_customer");

    ResponseEntity<Map> detail = restTemplate.getForEntity(
        url("/relationship-types/customer_owns_order"), Map.class);

    assertThat(detail.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(String.valueOf(detail.getBody().get("reverseName"))).isEqualTo("order_of_customer");
  }

  @Test
  @DisplayName("未知关系类型详情返回 404")
  void returnsNotFoundForUnknownType() {
    ResponseEntity<Map> detail = restTemplate.getForEntity(
        url("/relationship-types/unknown_type"), Map.class);

    assertThat(detail.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }
}
