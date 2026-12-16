package com.example.border.platform.runtime.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.WorkspaceId;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 实例存储与模型定义分离。
 *
 * <p>规格的两个验收点：
 * 1. 给 {@code Customer} 加可选属性后，旧实例仍可读、新属性返回空；
 * 2. 删除仍被实例引用的属性要被阻止，并给出受影响实例数。
 */
class ObjectInstanceStoreTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  private final ObjectInstanceStore store = new ObjectInstanceStore();

  @Test
  @DisplayName("新增可选属性后旧实例仍可读，新属性为空")
  void addingOptionalPropertyKeepsOldInstancesReadable() {
    store.save(WORKSPACE, new ObjectInstance(
        "c-1", "Customer", Map.of("name", "张三"), 1));

    // 模型侧新增 creditScore 属性，不触发任何数据回填。
    store.registerProperty(WORKSPACE, "Customer", "creditScore", true);

    ObjectInstance loaded = store.find(WORKSPACE, "c-1").orElseThrow();
    assertThat(loaded.get("name")).isEqualTo("张三");
    assertThat(loaded.get("creditScore")).isNull();
  }

  @Test
  @DisplayName("删除被实例引用的属性被阻止，并给出受影响实例数")
  void deletingReferencedPropertyIsBlocked() {
    store.registerProperty(WORKSPACE, "Customer", "name", false);
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "张三"), 1));
    store.save(WORKSPACE, new ObjectInstance("c-2", "Customer", Map.of("name", "李四"), 1));

    assertThatThrownBy(() -> store.removeProperty(WORKSPACE, "Customer", "name"))
        .isInstanceOf(PropertyInUseException.class)
        .hasMessageContaining("2");
  }

  @Test
  @DisplayName("未被引用的属性可以删除")
  void unreferencedPropertyCanBeRemoved() {
    store.registerProperty(WORKSPACE, "Customer", "creditScore", true);
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "张三"), 1));

    store.removeProperty(WORKSPACE, "Customer", "creditScore");

    assertThat(store.properties(WORKSPACE, "Customer")).doesNotContain("creditScore");
  }

  @Test
  @DisplayName("保存后可按键查找，更新会提升版本")
  void saveAndUpdate() {
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "张三"), 1));
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of("name", "张三丰"), 2));

    ObjectInstance loaded = store.find(WORKSPACE, "c-1").orElseThrow();
    assertThat(loaded.get("name")).isEqualTo("张三丰");
    assertThat(loaded.version()).isEqualTo(2);
  }

  @Test
  @DisplayName("删除后查不到")
  void delete() {
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));

    store.delete(WORKSPACE, "c-1");

    assertThat(store.find(WORKSPACE, "c-1")).isEmpty();
  }

  @Test
  @DisplayName("Workspace 之间看不到彼此的实例")
  void workspaceIsolation() {
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));

    assertThat(store.find(WorkspaceId.of("ws-b"), "c-1")).isEmpty();
    assertThat(store.listByType(WorkspaceId.of("ws-b"), "Customer")).isEmpty();
  }

  @Test
  @DisplayName("按类型列出实例")
  void listByType() {
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));
    store.save(WORKSPACE, new ObjectInstance("c-2", "Customer", Map.of(), 1));
    store.save(WORKSPACE, new ObjectInstance("o-1", "Order", Map.of(), 1));

    assertThat(store.listByType(WORKSPACE, "Customer"))
        .extracting(ObjectInstance::id)
        .containsExactly("c-1", "c-2");
  }

  @Test
  @DisplayName("实例内容不可变，外部持有的 Map 改不动已存的数据")
  void instanceContentIsImmutable() {
    Map<String, Object> mutable = new java.util.HashMap<>();
    mutable.put("name", "张三");
    store.save(WORKSPACE, new ObjectInstance("c-1", "Customer", mutable, 1));

    mutable.put("name", "被改掉了");

    assertThat(store.find(WORKSPACE, "c-1").orElseThrow().get("name")).isEqualTo("张三");
  }

  @Test
  @DisplayName("同一 Workspace 内 id 唯一且必填")
  void idIsRequired() {
    assertThatThrownBy(() -> store.save(WORKSPACE,
        new ObjectInstance("", "Customer", Map.of(), 1)))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
