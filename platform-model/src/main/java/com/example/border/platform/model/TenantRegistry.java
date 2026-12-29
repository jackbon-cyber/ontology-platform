package com.example.border.platform.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户注册表与 Workspace 归属。
 *
 * <p>默认租户自动存在，保证单租户部署零配置。Workspace 必须归属租户：
 * 允许为空会让隔离边界从第一天起就有漏洞。
 */
public final class TenantRegistry {

  private final Map<TenantId, Tenant> tenants = new LinkedHashMap<>();
  private final Map<String, TenantId> workspaceTenant = new LinkedHashMap<>();

  public TenantRegistry() {
    Tenant defaultTenant = Tenant.defaultTenant();
    tenants.put(defaultTenant.id(), defaultTenant);
  }

  /** 注册租户；重复注册返回已有租户。 */
  public Tenant register(String id, String name) {
    TenantId tenantId = TenantId.of(id);
    return tenants.computeIfAbsent(tenantId, ignored -> new Tenant(tenantId, name, true));
  }

  /** 默认租户。 */
  public Tenant requireDefault() {
    return tenants.get(TenantId.of(Tenant.DEFAULT_TENANT_ID));
  }

  /**
   * 租户是否已注册且启用。
   *
   * <p>为什么单独提供 exists 而不是让调用方捕获 tenant() 的异常：
   * 授权检查是高频布尔判定，异常驱动控制流会把「未注册」误报成系统错误并污染日志。
   * 未注册、空白或停用一律返回 false，由授权检查 fail-closed。
   *
   * @param tenantId 租户标识；可为空
   * @return 已注册且启用返回 true
   */
  public boolean exists(String tenantId) {
    if (tenantId == null || tenantId.isBlank()) {
      return false;
    }
    try {
      Tenant tenant = tenants.get(TenantId.of(tenantId));
      return tenant != null && tenant.enabled();
    } catch (RuntimeException invalid) {
      return false;
    }
  }

  /** 按标识查租户。 */
  public Tenant tenant(TenantId tenantId) {
    Tenant tenant = tenants.get(tenantId);
    if (tenant == null) {
      throw new IllegalArgumentException("租户不存在: " + tenantId.value());
    }
    return tenant;
  }

  /** 创建 Workspace，并绑定服务端解析出的租户。 */
  public String createWorkspace(String workspaceId, TenantId tenantId) {
    if (workspaceId == null || workspaceId.isBlank()) {
      throw new IllegalArgumentException("Workspace 标识不能为空");
    }
    if (tenantId == null) {
      throw new IllegalArgumentException("创建 Workspace 必须指定 tenant");
    }
    if (!tenants.containsKey(tenantId)) {
      throw new IllegalArgumentException("租户不存在: " + tenantId.value());
    }
    workspaceTenant.put(workspaceId, tenantId);
    return workspaceId;
  }

  /** Workspace 所属租户。 */
  public TenantId tenantOfWorkspace(String workspaceId) {
    TenantId tenantId = workspaceTenant.get(workspaceId);
    if (tenantId == null) {
      throw new IllegalArgumentException("Workspace 不存在: " + workspaceId);
    }
    return tenantId;
  }
}
