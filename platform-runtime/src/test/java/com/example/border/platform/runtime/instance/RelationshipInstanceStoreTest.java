package com.example.border.platform.runtime.instance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.WorkspaceId;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 关系实例。
 *
 * <p>关系实例与对象实例一样是数据、不是模型：它引用两端的对象 id，
 * 并在删除对象时被连带清理，否则会留下指向空气的边。
 */
class RelationshipInstanceStoreTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  private final ObjectInstanceStore objects = new ObjectInstanceStore();
  private final RelationshipInstanceStore relationships = new RelationshipInstanceStore(objects);

  @Test
  @DisplayName("保存关系后可分别从两端查到")
  void saveAndQueryBothEnds() {
    objects.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));
    objects.save(WORKSPACE, new ObjectInstance("o-1", "Order", Map.of(), 1));

    relationships.save(WORKSPACE,
        new RelationshipInstance("r-1", "placedBy", "o-1", "Order", "c-1", "Customer"));

    assertThat(relationships.findFrom(WORKSPACE, "o-1")).extracting(RelationshipInstance::id)
        .containsExactly("r-1");
    assertThat(relationships.findTo(WORKSPACE, "c-1")).extracting(RelationshipInstance::id)
        .containsExactly("r-1");
  }

  @Test
  @DisplayName("两端对象必须存在")
  void bothEndpointsMustExist() {
    objects.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));

    assertThatThrownBy(() -> relationships.save(WORKSPACE,
        new RelationshipInstance("r-1", "placedBy", "o-404", "Order", "c-1", "Customer")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("o-404");
  }

  @Test
  @DisplayName("删除对象时其关系实例被连带删除")
  void deletingObjectCascadesRelationships() {
    objects.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));
    objects.save(WORKSPACE, new ObjectInstance("o-1", "Order", Map.of(), 1));
    relationships.save(WORKSPACE,
        new RelationshipInstance("r-1", "placedBy", "o-1", "Order", "c-1", "Customer"));

    relationships.deleteByEndpoint(WORKSPACE, "o-1");

    assertThat(relationships.findFrom(WORKSPACE, "o-1")).isEmpty();
    assertThat(relationships.findTo(WORKSPACE, "c-1")).isEmpty();
  }

  @Test
  @DisplayName("Workspace 之间关系互不可见")
  void workspaceIsolation() {
    objects.save(WORKSPACE, new ObjectInstance("c-1", "Customer", Map.of(), 1));
    objects.save(WORKSPACE, new ObjectInstance("o-1", "Order", Map.of(), 1));
    relationships.save(WORKSPACE,
        new RelationshipInstance("r-1", "placedBy", "o-1", "Order", "c-1", "Customer"));

    assertThat(relationships.findFrom(WorkspaceId.of("ws-b"), "o-1")).isEmpty();
  }
}
