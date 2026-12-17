package com.example.border.platform.model.relationship;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 关系类型仓储的共享契约测试。
 *
 * <p>同一批断言既跑内存实现，也跑 JDBC 实现（后者需要真实 PostgreSQL，
 * 由 {@code JdbcRelationshipTypeRepositoryIT} 继承并提供实例）。
 * 这就是 5.5 的验收方式：两种实现的 HTTP/领域契约必须完全一致。
 */
abstract class RelationshipTypeRepositoryContract {

  /** 由子类提供被测实现。 */
  protected abstract RelationshipTypeRepository repository();

  @Test
  @DisplayName("保存后可读回且字段不变")
  void saveThenFind() {
    RelationshipTypeRepository repository = repository();
    RelationshipType type = new RelationshipType(
        "customer_to_order", "Customer", "Order", Cardinality.ONE_TO_MANY, "order_of_customer");
    repository.save(type);

    assertThat(repository.find("customer_to_order")).contains(type);
  }

  @Test
  @DisplayName("覆盖保存同一标识时更新而不是重复")
  void saveOverwrites() {
    RelationshipTypeRepository repository = repository();
    repository.save(new RelationshipType(
        "customer_to_order", "Customer", "Order", Cardinality.ONE_TO_MANY, "order_of_customer"));
    repository.save(new RelationshipType(
        "customer_to_order", "Customer", "Order", Cardinality.MANY_TO_MANY, "orders_of_customer"));

    assertThat(repository.all()).hasSize(1);
    assertThat(repository.find("customer_to_order").orElseThrow().cardinality())
        .isEqualTo(Cardinality.MANY_TO_MANY);
  }

  @Test
  @DisplayName("反向名冲突被拒绝，且原有数据不变")
  void rejectsDuplicateReverseName() {
    RelationshipTypeRepository repository = repository();
    repository.save(new RelationshipType(
        "a_to_b", "A", "B", Cardinality.ONE_TO_MANY, "shared_reverse"));

    assertThatThrownBy(() -> repository.save(new RelationshipType(
        "a_to_c", "A", "C", Cardinality.ONE_TO_MANY, "shared_reverse")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("shared_reverse");

    assertThat(repository.all()).hasSize(1);
    assertThat(repository.find("a_to_c")).isEmpty();
  }

  @Test
  @DisplayName("删除已存在返回 true，再次删除返回 false")
  void deleteReportsExistence() {
    RelationshipTypeRepository repository = repository();
    repository.save(new RelationshipType(
        "a_to_b", "A", "B", Cardinality.ONE_TO_ONE, "b_of_a"));

    assertThat(repository.delete("a_to_b")).isTrue();
    assertThat(repository.delete("a_to_b")).isFalse();
    assertThat(repository.all()).isEmpty();
  }

  @Test
  @DisplayName("查询未知标识返回空而不是异常")
  void findUnknownIsEmpty() {
    assertThat(repository().find("missing")).isEmpty();
  }
}
