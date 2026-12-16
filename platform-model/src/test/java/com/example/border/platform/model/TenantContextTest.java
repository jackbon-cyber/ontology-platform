package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 多租户归属与请求上下文（T1.1、T1.2）。
 *
 * <p>验收重点：默认租户可自动初始化；创建 Workspace 必须绑定服务端解析出的租户；
 * 请求头里的伪造 tenant_id 不得影响上下文。
 */
class TenantContextTest {

  @Test
  @DisplayName("未配置多租户时自动创建默认租户")
  void defaultTenantIsCreatedAutomatically() {
    TenantRegistry registry = new TenantRegistry();

    Tenant defaultTenant = registry.requireDefault();

    assertThat(defaultTenant.id().value()).isNotBlank();
    assertThat(defaultTenant.name()).isEqualTo("default");
    assertThat(defaultTenant.enabled()).isTrue();
  }

  @Test
  @DisplayName("创建 Workspace 不指定租户时失败")
  void workspaceRequiresTenant() {
    TenantRegistry registry = new TenantRegistry();

    assertThatThrownBy(() -> registry.createWorkspace("ws-a", null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("tenant");
  }

  @Test
  @DisplayName("服务端解析租户，请求头 tenant_id 被忽略")
  void tenantHeaderIsIgnored() {
    TenantRegistry registry = new TenantRegistry();
    Tenant tenant = registry.register("tenant-a", "Tenant A");
    TenantResolver resolver = new TenantResolver(registry, "tenant-a");

    Tenant resolved = resolver.resolve(Map.of("tenant_id", "attacker-tenant"));

    assertThat(resolved).isEqualTo(tenant);
  }

  @Test
  @DisplayName("租户上下文使用栈，嵌套结束后恢复外层")
  void tenantContextRestoresOuterScope() {
    TenantContext context = new TenantContext();
    TenantId outer = TenantId.of(UUID.randomUUID().toString());
    TenantId inner = TenantId.of(UUID.randomUUID().toString());

    context.callInTenant(outer, () -> {
      assertThat(context.requireCurrent()).isEqualTo(outer);
      context.runInTenant(inner, () ->
          assertThat(context.requireCurrent()).isEqualTo(inner));
      assertThat(context.requireCurrent()).isEqualTo(outer);
      return null;
    });

    assertThat(context.current()).isEmpty();
  }

  @Test
  @DisplayName("缺少租户上下文时安全失败")
  void missingTenantContextFailsClosed() {
    TenantContext context = new TenantContext();

    assertThatThrownBy(context::requireCurrent)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("租户");
  }
}
