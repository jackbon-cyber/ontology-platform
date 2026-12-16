package com.example.border.platform.runtime.instance;

import com.example.border.platform.model.WorkspaceId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 对象实例存储（内存实现）。
 *
 * <p>与模型定义分开管理：这里只认识「类型名 → 属性集合」，
 * 不持有任何 {@code ObjectTypeDef}。规格要求的两个行为因此可以自然成立：
 *
 * <ul>
 *   <li>新增可选属性：只是往属性注册表里加一行，旧实例读出来就是 null；
 *   <li>删除被引用的属性：扫描实例计数后拒绝，并报出受影响实例数。
 * </ul>
 *
 * <p>所有状态按 {@link WorkspaceId} 分桶，天然隔离。
 */
public class ObjectInstanceStore {

  /** Workspace → (类型 → (实例 id → 实例))。 */
  private final Map<WorkspaceId, Map<String, Map<String, ObjectInstance>>> instances =
      new LinkedHashMap<>();

  /** Workspace → (类型 → 属性名集合)。描述「模型侧声明了哪些属性」。 */
  private final Map<WorkspaceId, Map<String, Set<String>>> properties = new LinkedHashMap<>();

  /** Workspace → (类型 → 必填属性名集合)。 */
  private final Map<WorkspaceId, Map<String, Set<String>>> requiredPropertiesMap =
      new LinkedHashMap<>();

  /**
   * 保存（新增或更新）实例。
   *
   * @param workspace 所属 Workspace
   * @param instance  实例
   */
  public void save(WorkspaceId workspace, ObjectInstance instance) {
    byType(workspace, instance.objectType()).put(instance.id(), instance);
  }

  /** 按 id 查找。 */
  public Optional<ObjectInstance> find(WorkspaceId workspace, String id) {
    return instances.getOrDefault(workspace, Map.of()).values().stream()
        .map(table -> table.get(id))
        .filter(java.util.Objects::nonNull)
        .findFirst();
  }

  /** 按类型列出实例，保持保存顺序。 */
  public List<ObjectInstance> listByType(WorkspaceId workspace, String objectType) {
    return new ArrayList<>(byType(workspace, objectType).values());
  }

  /** 删除实例。 */
  public void delete(WorkspaceId workspace, String id) {
    instances.getOrDefault(workspace, Map.of()).values()
        .forEach(table -> table.remove(id));
  }

  /**
   * 在模型侧登记一个属性声明。
   *
   * <p>不做数据回填：旧实例读该属性自然是 null，这正是规格要的行为。
   *
   * @param workspace  所属 Workspace
   * @param objectType 对象类型
   * @param property   属性名
   * @param optional   是否可选
   */
  public void registerProperty(
      WorkspaceId workspace, String objectType, String property, boolean optional) {
    propertyRegistry(workspace, objectType).add(property);
    if (!optional) {
      // 必填属性的语义由校验器负责；这里只记录声明本身。
      requiredRegistry(workspace, objectType).add(property);
    }
  }

  /**
   * 删除属性声明。
   *
   * @throws PropertyInUseException 仍有实例持有该属性的非空值
   */
  public void removeProperty(WorkspaceId workspace, String objectType, String property) {
    int affected = (int) listByType(workspace, objectType).stream()
        .filter(instance -> instance.has(property))
        .count();
    if (affected > 0) {
      throw new PropertyInUseException(objectType, property, affected);
    }
    propertyRegistry(workspace, objectType).remove(property);
    requiredRegistry(workspace, objectType).remove(property);
  }

  /** 某类型已声明的属性名。 */
  public Set<String> properties(WorkspaceId workspace, String objectType) {
    return Set.copyOf(propertyRegistry(workspace, objectType));
  }

  /** 某类型已声明的必填属性名。 */
  public Set<String> requiredProperties(WorkspaceId workspace, String objectType) {
    return Set.copyOf(requiredPropertiesMap.getOrDefault(workspace, Map.of())
        .getOrDefault(objectType, Set.of()));
  }

  private Map<String, ObjectInstance> byType(WorkspaceId workspace, String objectType) {
    return instances
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashMap<>());
  }

  private Set<String> propertyRegistry(WorkspaceId workspace, String objectType) {
    return properties
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashSet<>());
  }

  private Set<String> requiredRegistry(WorkspaceId workspace, String objectType) {
    return requiredPropertiesMap
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashSet<>());
  }
}
