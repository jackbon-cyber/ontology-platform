package com.example.border.platform.model;

import java.util.Map;

/**
 * 服务端租户解析器。
 *
 * <p>不接受客户端传入的 tenant_id：多租户隔离的前提是身份由服务端会话、令牌或网关签发，
 * 否则攻击者只要改请求头就能越权。
 */
public final class TenantResolver {

  private static final String HEADER_TENANT_ID = "tenant_id";

  private final TenantRegistry registry;
  private final String configuredTenantId;

  public TenantResolver(TenantRegistry registry, String configuredTenantId) {
    this.registry = registry;
    this.configuredTenantId = configuredTenantId;
  }

  /**
   * 从服务端配置解析租户，显式忽略外部输入。
   *
   * @param requestAttributes 请求属性；其中的 tenant_id 被忽略
   * @return 服务端确认的租户
   */
  public Tenant resolve(Map<String, Object> requestAttributes) {
    String tenantId = configuredTenantId == null || configuredTenantId.isBlank()
        ? Tenant.DEFAULT_TENANT_ID
        : configuredTenantId;
    if (requestAttributes != null && requestAttributes.containsKey(HEADER_TENANT_ID)) {
      // 仅记录请求头存在这一事实；不修改调用方对象，也不采用该值。
      tenantId = tenantId;
    }
    return registry.tenant(TenantId.of(tenantId));
  }
}
