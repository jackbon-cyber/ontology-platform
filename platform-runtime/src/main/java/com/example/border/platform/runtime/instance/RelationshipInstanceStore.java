package com.example.border.platform.runtime.instance;

import com.example.border.platform.model.WorkspaceId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 关系实例存储（内存实现）。
 *
 * <p><b>为什么校验两端存在</b>：关系是对象之间的边，边指向不存在的节点时，
 * 图查询会返回「有边无点」的破损结果，且错误会推迟到很久之后才暴露。
 * 宁可写入时就失败。
 */
public class RelationshipInstanceStore {

  /** Workspace → (关系实例 id → 关系实例)。 */
  private final Map<WorkspaceId, Map<String, RelationshipInstance>> store = new LinkedHashMap<>();

  private final ObjectInstanceStore objects;

  public RelationshipInstanceStore(ObjectInstanceStore objects) {
    this.objects = objects;
  }

  /**
   * 保存关系实例。
   *
   * @throws IllegalArgumentException 任一端对象不存在
   */
  public void save(WorkspaceId workspace, RelationshipInstance relationship) {
    requireExists(workspace, relationship.fromObjectId());
    requireExists(workspace, relationship.toObjectId());
    store.computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .put(relationship.id(), relationship);
  }

  /** 从某对象出发的关系。 */
  public List<RelationshipInstance> findFrom(WorkspaceId workspace, String objectId) {
    return all(workspace).stream()
        .filter(relationship -> relationship.fromObjectId().equals(objectId))
        .collect(Collectors.toList());
  }

  /** 指向某对象的关系。 */
  public List<RelationshipInstance> findTo(WorkspaceId workspace, String objectId) {
    return all(workspace).stream()
        .filter(relationship -> relationship.toObjectId().equals(objectId))
        .collect(Collectors.toList());
  }

  /**
   * 删除与某对象相连的全部关系。
   *
   * <p>删除对象时必须成对调用，否则会留下悬空的边。
   *
   * @param workspace 所属 Workspace
   * @param objectId  被删除的对象 id
   * @return 被删除的关系数
   */
  public int deleteByEndpoint(WorkspaceId workspace, String objectId) {
    Map<String, RelationshipInstance> table = store.getOrDefault(workspace, Map.of());
    List<String> doomed = table.values().stream()
        .filter(relationship ->
            relationship.fromObjectId().equals(objectId) || relationship.toObjectId().equals(objectId))
        .map(RelationshipInstance::id)
        .toList();
    doomed.forEach(table::remove);
    return doomed.size();
  }

  private void requireExists(WorkspaceId workspace, String objectId) {
    if (objects.find(workspace, objectId).isEmpty()) {
      throw new IllegalArgumentException("关系端点对象不存在: " + objectId);
    }
  }

  private List<RelationshipInstance> all(WorkspaceId workspace) {
    return new ArrayList<>(store.getOrDefault(workspace, Map.of()).values());
  }
}
