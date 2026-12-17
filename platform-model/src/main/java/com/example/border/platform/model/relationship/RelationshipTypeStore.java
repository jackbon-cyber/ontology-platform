package com.example.border.platform.model.relationship;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * 关系类型的存储（内存实现）。
 *
 * <p>按 Workspace 分桶，与 {@code InMemoryModelRegistry} 的做法一致：
 * 任意查询先取当前 Workspace 的桶，天然不会跨租户。
 *
 * <p>反向名在同一源对象类型下必须唯一：否则从目标端反查时无法确定用哪个名字，
 * 图查询会静默返回其中一个，排查成本很高。
 */
public class RelationshipTypeStore {

  /** Workspace → (关系类型 id → 定义)。 */
  private final Map<String, Map<String, RelationshipType>> byWorkspace = new LinkedHashMap<>();

  /** Workspace → (源对象类型 → 已占用的反向名集合)。 */
  private final Map<String, Map<String, Set<String>>> reverseNames = new LinkedHashMap<>();

  /**
   * 保存关系类型。
   *
   * @param workspace 所属 Workspace
   * @param type      关系类型
   * @throws IllegalStateException 同源对象上反向名冲突
   */
  public void save(String workspace, RelationshipType type) {
    Set<String> used = reverseNames
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(type.sourceObjectType(), key -> new TreeSet<>());
    Optional<RelationshipType> existing = find(workspace, type.id());
    if (existing.isPresent()) {
      // 更新：先释放旧反向名，再占用新名。
      used.remove(existing.get().reverseName());
    }
    if (used.contains(type.reverseName())) {
      throw new IllegalStateException(
          "反向关系名已被占用: " + type.sourceObjectType() + "." + type.reverseName());
    }
    used.add(type.reverseName());
    byWorkspace.computeIfAbsent(workspace, key -> new LinkedHashMap<>()).put(type.id(), type);
  }

  /** 按标识查询。 */
  public Optional<RelationshipType> find(String workspace, String id) {
    return Optional.ofNullable(
        byWorkspace.getOrDefault(workspace, Map.of()).get(id));
  }

  /** 某个 Workspace 的全部关系类型，按创建顺序。 */
  public List<RelationshipType> all(String workspace) {
    return new ArrayList<>(byWorkspace.getOrDefault(workspace, Map.of()).values());
  }

  /**
   * 删除关系类型。
   *
   * @return 是否确实删除了某项
   */
  public boolean delete(String workspace, String id) {
    Map<String, RelationshipType> table = byWorkspace.getOrDefault(workspace, Map.of());
    RelationshipType removed = table.remove(id);
    if (removed == null) {
      return false;
    }
    reverseNames.getOrDefault(workspace, Map.of())
        .getOrDefault(removed.sourceObjectType(), Set.of())
        .remove(removed.reverseName());
    return true;
  }
}
