package com.example.border.platform.model.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 关系类型与基数的单元约束。 */
class RelationshipTypeTest {

  @Test
  @DisplayName("合法关系类型可构造并保留字段")
  void keepsFields() {
    RelationshipType type = new RelationshipType(
        "customer_owns_order", "Customer", "Order", Cardinality.ONE_TO_MANY, "order_of_customer");

    assertThat(type.cardinality()).isEqualTo(Cardinality.ONE_TO_MANY);
    assertThat(type.reverseName()).isEqualTo("order_of_customer");
  }

  @Test
  @DisplayName("空标识被拒绝")
  void rejectsBlankId() {
    assertThatThrownBy(() -> new RelationshipType(
        " ", "Customer", "Order", Cardinality.ONE_TO_MANY, "order_of_customer"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("标识");
  }

  @Test
  @DisplayName("非法基数被拒绝")
  void rejectsUnknownCardinality() {
    assertThatThrownBy(() -> Cardinality.parse("SOME_TO_NONE"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("SOME_TO_NONE");
  }

  @Test
  @DisplayName("基数解析忽略大小写")
  void parsesCaseInsensitively() {
    assertThat(Cardinality.parse("many_to_many")).isEqualTo(Cardinality.MANY_TO_MANY);
  }

  @Test
  @DisplayName("反向名冲突时存储层拒绝")
  void storeRejectsDuplicateReverseName() {
    RelationshipTypeStore store = new RelationshipTypeStore();
    store.save("ws", new RelationshipType(
        "a_to_b", "A", "B", Cardinality.ONE_TO_MANY, "shared"));

    assertThatThrownBy(() -> store.save("ws", new RelationshipType(
        "a_to_c", "A", "C", Cardinality.ONE_TO_MANY, "shared")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("shared");
  }

  @Test
  @DisplayName("不同 Workspace 互不影响")
  void isolatesWorkspaces() {
    RelationshipTypeStore store = new RelationshipTypeStore();
    store.save("ws-1", new RelationshipType(
        "a_to_b", "A", "B", Cardinality.ONE_TO_MANY, "shared"));

    assertThat(store.all("ws-2")).isEmpty();
  }
}
