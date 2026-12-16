package com.example.border.platform.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 跨租户访问矩阵（T4.1）。
 *
 * <p>所有入口（API、SDK、MCP、异步、缓存、日志、导出）共用同一条判定：
 * 先由租户上下文确定身份，再校验 Workspace 归属，最后才读数据。
 * 任何入口都不能因为实现路径不同而绕过这一条。
 */
public final class TenantIsolationMatrix {

  /** 需要覆盖的入口清单。 */
  public static final java.util.List<String> ENTRY_POINTS =
      java.util.List.of("API", "SDK", "MCP", "ASYNC", "CACHE", "LOG", "EXPORT");

  private final TenantRegistry registry;
  private final Map<String, Map<String, Map<String, Object>>> data = new LinkedHashMap<>();

  /**
   * @param registry 租户与 Workspace 归属来源
   */
  public TenantIsolationMatrix(TenantRegistry registry) {
    this.registry = registry;
  }

  /** 写入某租户某 Workspace 的数据。 */
  public void write(TenantId tenant, String workspaceId, String id, Map<String, Object> values) {
    requireTenantOwnsWorkspace(tenant, workspaceId);
    data.computeIfAbsent(tenant.value(), ignored -> new LinkedHashMap<>())
        .computeIfAbsent(workspaceId, ignored -> new LinkedHashMap<>())
        .put(id, Map.copyOf(values));
  }

  /**
   * 按入口读取数据。
   *
   * @param entryPoint 入口名，仅用于诊断；所有入口共享同一判定
   * @param tenant     已由服务端解析的租户
   * @param workspaceId Workspace
   * @param id         数据标识
   * @return 命中数据；跨租户或未知时为空
   */
  public Optional<Object> read(String entryPoint, TenantId tenant, String workspaceId, String id) {
    if (tenant == null) {
      throw new IllegalArgumentException("入口 " + entryPoint + " 必须携带租户上下文");
    }
    if (workspaceId == null || id == null) {
      return Optional.empty();
    }
    TenantId owner = registry.tenantOfWorkspace(workspaceId);
    if (!owner.equals(tenant)) {
      return Optional.empty();
    }
    return Optional.ofNullable(
        data.getOrDefault(tenant.value(), Map.of())
            .getOrDefault(workspaceId, Map.of())
            .get(id));
  }

  private void requireTenantOwnsWorkspace(TenantId tenant, String workspaceId) {
    if (tenant == null) {
      throw new IllegalArgumentException("写入必须指定租户");
    }
    if (!registry.tenantOfWorkspace(workspaceId).equals(tenant)) {
      throw new IllegalArgumentException("Workspace " + workspaceId + " 不属于租户 " + tenant.value());
    }
  }
}
