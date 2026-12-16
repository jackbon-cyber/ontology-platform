package com.example.border.platform.model;

/**
 * 租户定义。
 *
 * @param id      租户标识
 * @param name    租户名称
 * @param enabled 是否启用；停用租户在会话期内也应被拒绝
 */
public record Tenant(TenantId id, String name, boolean enabled) {

  public static final String DEFAULT_TENANT_ID = "default";
  public static final String DEFAULT_TENANT_NAME = "default";

  public Tenant {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("租户名称不能为空");
    }
  }

  /** 单租户部署使用的默认租户。 */
  public static Tenant defaultTenant() {
    return new Tenant(TenantId.of(DEFAULT_TENANT_ID), DEFAULT_TENANT_NAME, true);
  }
}
