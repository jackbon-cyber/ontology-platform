package com.example.border.platform.model.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 事件定义、发布记录与存储的单元约束。 */
class EventDefinitionTest {

  @Test
  @DisplayName("空标识被拒绝")
  void rejectsBlankId() {
    assertThatThrownBy(() -> new EventDefinition(" ", "名", "Order", Map.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("标识");
  }

  @Test
  @DisplayName("载荷 Schema 被冻结，外部改动不影响定义")
  void freezesPayloadSchema() {
    Map<String, String> schema = new java.util.HashMap<>(Map.of("orderId", "string"));
    EventDefinition definition = new EventDefinition("e", "名", "Order", schema);
    schema.put("injected", "string");

    assertThat(definition.payloadSchema()).containsOnlyKeys("orderId");
    assertThatThrownBy(() -> definition.payloadSchema().put("x", "y"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("修改载荷产生新对象而不是就地改动")
  void withPayloadSchemaReturnsNewInstance() {
    EventDefinition original = new EventDefinition("e", "名", "Order", Map.of("a", "string"));
    EventDefinition updated = original.withPayloadSchema(Map.of("a", "string", "b", "decimal"));

    assertThat(original.payloadSchema()).containsOnlyKeys("a");
    assertThat(updated.payloadSchema()).containsOnlyKeys("a", "b");
  }

  @Test
  @DisplayName("重复创建同名事件失败")
  void storeRejectsDuplicate() {
    EventStore store = new EventStore();
    EventDefinition definition = new EventDefinition("e", "名", "Order", Map.of());
    store.create("ws", definition);

    assertThatThrownBy(() -> store.create("ws", definition))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("e");
  }

  @Test
  @DisplayName("发布未定义事件失败")
  void rejectsPublishingUndefined() {
    EventStore store = new EventStore();

    assertThatThrownBy(() -> store.publish("ws", new EventPublication("missing", Map.of(), Instant.now())))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("missing");
  }

  @Test
  @DisplayName("发布记录按事件名过滤并按顺序返回")
  void filtersPublications() {
    EventStore store = new EventStore();
    store.create("ws", new EventDefinition("a", "A", "Order", Map.of()));
    store.create("ws", new EventDefinition("b", "B", "Order", Map.of()));
    store.publish("ws", new EventPublication("a", Map.of("n", 1), Instant.now()));
    store.publish("ws", new EventPublication("b", Map.of("n", 2), Instant.now()));

    assertThat(store.publications("ws", "a")).hasSize(1);
    assertThat(store.publications("ws", null)).hasSize(2);
  }
}
