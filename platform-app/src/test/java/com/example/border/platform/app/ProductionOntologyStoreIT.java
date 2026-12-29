package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.app.runtime.OrderExceptionSeverityFunction;
import com.example.border.platform.app.runtime.ProductionOntologyStore;
import com.example.border.ontology.loader.OntologyLoader;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 订单异常权威本体与持久化基线测试。
 *
 * <p>覆盖 YAML 严格加载、JDBC/H2 真实持久化、重复业务键幂等、
 * 属性查询与有界图遍历。
 */
class ProductionOntologyStoreIT {

  @TempDir
  Path tempDir;

  @Test
  @DisplayName("订单异常 YAML 权威模型严格加载成功且非法目录被拒绝")
  void loadsAuthoritativeOntologyAndRejectsInvalidDirectory() throws Exception {
    Path ontologyDir = Path.of("src/main/resources/ontology/order-exception");
    var ontology = new OntologyLoader().load(ontologyDir);
    assertThat(ontology.objectTypes()).containsKeys("oe_order", "oe_order_exception_ticket");
    assertThat(ontology.actionTypes()).containsKey("resolveOrderException");
    assertThat(ontology.linkTypes()).containsKey("ORDER_HAS_EXCEPTION");

    Files.createDirectories(tempDir.resolve("object-types"));
    Files.writeString(tempDir.resolve("ontology.yaml"), "id: invalid\nversion: 1.0.0\n"
        + "domain: invalid\nproperties: []\nobjectTypes: []\nlinkTypes: []\n"
        + "actionTypes: []\nfunctions: []\nroles: roles.yaml\n");
    assertThatThrownBy(() -> new OntologyLoader().load(tempDir))
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  @DisplayName("对象与关系实例落库后重建仓储仍可查询，重复业务键幂等")
  void persistsInstancesAcrossRestartAndIsIdempotent() throws Exception {
    String jdbcUrl = "jdbc:h2:file:" + tempDir.resolve("order-exception-db") + ";DB_CLOSE_DELAY=0";
    try (ProductionOntologyStore first = new ProductionOntologyStore(jdbcUrl, "sa", "")) {
      first.saveObject("default", "ws-a", "ORD-1001", new ObjectInstance(
          "order-ORD-1001", "oe_order", Map.of("order_code", "ORD-1001", "status", "EXCEPTION"), 1));
      first.saveObject("default", "ws-a", "ORD-1001", new ObjectInstance(
          "order-ORD-1001", "oe_order", Map.of("order_code", "ORD-1001", "status", "EXCEPTION"), 1));
      first.saveObject("default", "ws-a", "TKT-9001", new ObjectInstance(
          "ticket-TKT-9001", "oe_order_exception_ticket",
          Map.of("ticket_code", "TKT-9001", "order_code", "ORD-1001",
              "severity", "HIGH", "resolution_status", "OPEN"), 1));
      first.saveRelationship("default", "ws-a", new RelationshipInstance(
          "rel-1", "ORDER_HAS_EXCEPTION",
          "order-ORD-1001", "oe_order", "ticket-TKT-9001", "oe_order_exception_ticket"));
    }
    try (ProductionOntologyStore restarted = new ProductionOntologyStore(jdbcUrl, "sa", "")) {
      List<ObjectInstance> orders = restarted.listByType("default", "ws-a", "oe_order");
      assertThat(orders).hasSize(1);
      assertThat(orders.get(0).get("status")).isEqualTo("EXCEPTION");
      assertThat(restarted.findRelationshipsFrom("default", "ws-a", "order-ORD-1001"))
          .extracting(RelationshipInstance::toObjectId)
          .containsExactly("ticket-TKT-9001");
      assertThat(restarted.queryByProperties("default", "ws-a", "oe_order",
          Map.of("order_code", "ORD-1001"))).hasSize(1);
    }
  }

  @Test
  @DisplayName("异常等级判定使用 BigDecimal 精度敏感字段")
  void assessesSeverityWithBigDecimal() {
    assertThat(OrderExceptionSeverityFunction.assess(
        new BigDecimal("12000.00"), 0)).isEqualTo("HIGH");
    assertThat(OrderExceptionSeverityFunction.assess(
        new BigDecimal("500.00"), 31)).isEqualTo("HIGH");
    assertThat(OrderExceptionSeverityFunction.assess(
        new BigDecimal("500.00"), 1)).isEqualTo("MEDIUM");
  }
}
