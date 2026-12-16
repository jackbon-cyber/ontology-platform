package com.example.border.platform.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户基础设施标识生成器（T2.3）。
 *
 * <p>缓存键、异步任务载荷与日志上下文共用同一套语义：
 * 没有 tenant_id 的键不允许生成，避免单租户阶段漏掉租户维度。
 */
public final class TenantScopedKeys {

  private TenantScopedKeys() {
  }

  /** 生成租户隔离的缓存键，如 {@code ontology:t-a:ws-a:model:1}。 */
  public static String cacheKey(TenantId tenant, WorkspaceId workspace, String resource) {
    require(tenant, workspace, resource);
    return "ontology:" + tenant.value() + ":" + workspace.value() + ":" + resource;
  }

  /** 生成携带租户与 Workspace 的异步任务载荷；调用方字段不可覆盖隔离字段。 */
  public static Map<String, Object> asyncPayload(
      TenantId tenant, WorkspaceId workspace, Map<String, Object> payload) {
    require(tenant, workspace, "async");
    Map<String, Object> scoped = new LinkedHashMap<>();
    if (payload != null) {
      payload.forEach((key, value) -> {
        if (!"tenant_id".equals(key) && !"workspace_id".equals(key)) {
          scoped.put(key, value);
        }
      });
    }
    scoped.put("tenant_id", tenant.value());
    scoped.put("workspace_id", workspace.value());
    return Map.copyOf(scoped);
  }

  /** 生成日志上下文；不允许调用方覆盖租户字段。 */
  public static Map<String, String> logContext(
      TenantId tenant, WorkspaceId workspace, String traceId) {
    require(tenant, workspace, "log");
    Map<String, String> context = new LinkedHashMap<>();
    context.put("tenant_id", tenant.value());
    context.put("workspace_id", workspace.value());
    context.put("trace_id", traceId == null ? "" : traceId);
    return Map.copyOf(context);
  }

  private static void require(TenantId tenant, WorkspaceId workspace, String resource) {
    if (tenant == null || workspace == null || resource == null || resource.isBlank()) {
      throw new IllegalArgumentException("租户、Workspace 与资源标识均不能为空");
    }
  }
}
