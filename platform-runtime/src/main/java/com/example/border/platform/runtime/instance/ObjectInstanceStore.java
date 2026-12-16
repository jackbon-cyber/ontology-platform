package com.example.border.platform.runtime.instance;

import com.example.border.platform.model.Tenant;
import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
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
 * <p>所有状态按租户与 {@link WorkspaceId} 两级分桶，天然隔离。
 * 原有只带 Workspace 的方法保持可用：它们使用当前租户上下文，
 * 没有上下文时退化为默认租户，因此单租户部署行为与 V1.0 完全一致。
 */
public class ObjectInstanceStore {

  private final TenantContext tenantContext;

  /** Tenant → (Workspace → (类型 → (实例 id → 实例)))。 */
  private final Map<TenantId, Map<WorkspaceId, Map<String, Map<String, ObjectInstance>>>> instances =
      new LinkedHashMap<>();

  /** Tenant → (Workspace → (类型 → 属性名集合))。描述「模型侧声明了哪些属性」。 */
  private final Map<TenantId, Map<WorkspaceId, Map<String, Set<String>>>> properties =
      new LinkedHashMap<>();

  /** Tenant → (Workspace → (类型 → 必填属性名集合))。 */
  private final Map<TenantId, Map<WorkspaceId, Map<String, Set<String>>>> requiredPropertiesMap =
      new LinkedHashMap<>();

  /** 使用默认租户上下文。 */
  public ObjectInstanceStore() {
    this(new TenantContext());
  }

  /**
   * @param tenantContext 请求级租户上下文；缺失时退化为默认租户
   */
  public ObjectInstanceStore(TenantContext tenantContext) {
    this.tenantContext = tenantContext == null ? new TenantContext() : tenantContext;
  }

  /**
   * 当前生效的租户。
   *
   * <p>没有上下文时返回默认租户，而不是抛异常：单租户部署和既有调用方
   * 不应因为引入租户维度而失败。
   *
   * @return 当前租户
   */
  protected TenantId currentTenant() {
    return tenantContext.current().orElse(TenantId.of(Tenant.DEFAULT_TENANT_ID));
  }

  /**
   * 保存（新增或更新）实例。
   *
   * @param workspace 所属 Workspace
   * @param instance  实例
   */
  public void save(WorkspaceId workspace, ObjectInstance instance) {
    save(currentTenant(), workspace, instance);
  }

  /** 在指定租户下保存实例。 */
  public void save(TenantId tenant, WorkspaceId workspace, ObjectInstance instance) {
    byType(tenant, workspace, instance.objectType()).put(instance.id(), instance);
  }

  /** 按 id 查找。 */
  public Optional<ObjectInstance> find(WorkspaceId workspace, String id) {
    return find(currentTenant(), workspace, id);
  }

  /** 在指定租户下按 id 查找。 */
  public Optional<ObjectInstance> find(TenantId tenant, WorkspaceId workspace, String id) {
    return instances.getOrDefault(tenant, Map.of())
        .getOrDefault(workspace, Map.of())
        .values().stream()
        .map(table -> table.get(id))
        .filter(java.util.Objects::nonNull)
        .findFirst();
  }

  /** 按类型列出实例，保持保存顺序。 */
  public List<ObjectInstance> listByType(WorkspaceId workspace, String objectType) {
    return listByType(currentTenant(), workspace, objectType);
  }

  /** 在指定租户下按类型列出实例。 */
  public List<ObjectInstance> listByType(TenantId tenant, WorkspaceId workspace, String objectType) {
    return new ArrayList<>(byType(tenant, workspace, objectType).values());
  }

  /** 删除实例。 */
  public void delete(WorkspaceId workspace, String id) {
    delete(currentTenant(), workspace, id);
  }

  /** 在指定租户下删除实例。 */
  public void delete(TenantId tenant, WorkspaceId workspace, String id) {
    instances.getOrDefault(tenant, Map.of())
        .getOrDefault(workspace, Map.of())
        .values()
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
    registerProperty(currentTenant(), workspace, objectType, property, optional);
  }

  /** 在指定租户下登记属性声明。 */
  public void registerProperty(
      TenantId tenant, WorkspaceId workspace, String objectType, String property,
      boolean optional) {
    propertyRegistry(tenant, workspace, objectType).add(property);
    if (!optional) {
      // 必填属性的语义由校验器负责；这里只记录声明本身。
      requiredRegistry(tenant, workspace, objectType).add(property);
    }
  }

  /**
   * 删除属性声明。
   *
   * @throws PropertyInUseException 仍有实例持有该属性的非空值
   */
  public void removeProperty(WorkspaceId workspace, String objectType, String property) {
    removeProperty(currentTenant(), workspace, objectType, property);
  }

  /**
   * 在指定租户下删除属性声明。
   *
   * @throws PropertyInUseException 仍有实例持有该属性的非空值
   */
  public void removeProperty(
      TenantId tenant, WorkspaceId workspace, String objectType, String property) {
    int affected = (int) listByType(tenant, workspace, objectType).stream()
        .filter(instance -> instance.has(property))
        .count();
    if (affected > 0) {
      throw new PropertyInUseException(objectType, property, affected);
    }
    propertyRegistry(tenant, workspace, objectType).remove(property);
    requiredRegistry(tenant, workspace, objectType).remove(property);
  }

  /** 某类型已声明的属性名。 */
  public Set<String> properties(WorkspaceId workspace, String objectType) {
    return properties(currentTenant(), workspace, objectType);
  }

  /** 指定租户下某类型已声明的属性名。 */
  public Set<String> properties(TenantId tenant, WorkspaceId workspace, String objectType) {
    return Set.copyOf(propertyRegistry(tenant, workspace, objectType));
  }

  /** 某类型已声明的必填属性名。 */
  public Set<String> requiredProperties(WorkspaceId workspace, String objectType) {
    return requiredProperties(currentTenant(), workspace, objectType);
  }

  /** 指定租户下某类型已声明的必填属性名。 */
  public Set<String> requiredProperties(TenantId tenant, WorkspaceId workspace, String objectType) {
    return Set.copyOf(requiredPropertiesMap.getOrDefault(tenant, Map.of())
        .getOrDefault(workspace, Map.of())
        .getOrDefault(objectType, Set.of()));
  }

  private Map<String, ObjectInstance> byType(
      TenantId tenant, WorkspaceId workspace, String objectType) {
    return instances
        .computeIfAbsent(tenant, key -> new LinkedHashMap<>())
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashMap<>());
  }

  private Set<String> propertyRegistry(TenantId tenant, WorkspaceId workspace, String objectType) {
    return properties
        .computeIfAbsent(tenant, key -> new LinkedHashMap<>())
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashSet<>());
  }

  private Set<String> requiredRegistry(TenantId tenant, WorkspaceId workspace, String objectType) {
    return requiredPropertiesMap
        .computeIfAbsent(tenant, key -> new LinkedHashMap<>())
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .computeIfAbsent(objectType, key -> new LinkedHashSet<>());
  }
}
