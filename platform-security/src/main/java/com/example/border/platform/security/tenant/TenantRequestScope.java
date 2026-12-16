package com.example.border.platform.security.tenant;

import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantId;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 请求级租户作用域（T1.2）。
 *
 * <p>租户只能由服务端会话中的 Workspace 归属推导。
 * 客户端请求头（如 {@code tenant_id}、{@code X-Tenant-Id}）一律不参与判定：
 * 只要采信其中一个，隔离就退化为“客户端说了算”。
 *
 * <p>未知 Workspace 直接拒绝，不回落到默认租户，否则错误的会话会被静默当成默认租户处理。
 */
public final class TenantRequestScope {

  /** 明确忽略的客户端请求头。 */
  public static final java.util.List<String> IGNORED_CLIENT_HEADERS =
      java.util.List.of("tenant_id", "X-Tenant-Id", "x-tenant-id");

  private final TenantRegistry registry;
  private final TenantContext context;

  /**
   * @param registry 租户与 Workspace 归属
   * @param context  请求级租户上下文
   */
  public TenantRequestScope(TenantRegistry registry, TenantContext context) {
    if (registry == null || context == null) {
      throw new IllegalArgumentException("租户注册表与上下文不能为空");
    }
    this.registry = registry;
    this.context = context;
  }

  /**
   * 在会话对应的租户作用域内执行请求。
   *
   * @param session          服务端已认证会话
   * @param requestHeaders   客户端请求头；仅用于丢弃，不参与判定
   * @param body             请求处理逻辑
   * @param <T>              返回值类型
   * @return 请求处理结果
   */
  public <T> T callWithSession(Session session, Map<String, String> requestHeaders,
      Supplier<T> body) {
    if (session == null) {
      throw new IllegalArgumentException("请求必须携带已认证会话");
    }
    if (body == null) {
      throw new IllegalArgumentException("请求处理逻辑不能为空");
    }
    // 请求头完全不参与判定：既不读取也不修改调用方对象，下游无法误用。
    TenantId tenant = registry.tenantOfWorkspace(session.workspaceId());
    return context.callInTenant(tenant, body);
  }

  /** 当前租户；必须在 {@link #callWithSession} 内调用。 */
  public TenantId currentTenant() {
    return context.requireCurrent();
  }
}
