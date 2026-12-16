package com.example.border.platform.security.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.Tenant;
import com.example.border.platform.model.TenantContext;
import com.example.border.platform.model.TenantRegistry;
import com.example.border.platform.security.sso.Session;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T1.2：请求入口的租户解析来自服务端会话，客户端请求头一律不采信。 */
class TenantRequestScopeTest {

  private static final String WORKSPACE = "ws-a";

  private TenantRegistry registryWithTenantA() {
    TenantRegistry registry = new TenantRegistry();
    Tenant tenantA = registry.register("tenant-a", "Tenant A");
    registry.createWorkspace(WORKSPACE, tenantA.id());
    return registry;
  }

  private Session session() {
    return new Session("token", "user-1", WORKSPACE, "ANALYST", "OIDC",
        Instant.now().plusSeconds(600));
  }

  @Test
  @DisplayName("租户由会话的 Workspace 归属解析")
  void resolvesTenantFromSession() {
    TenantRegistry registry = registryWithTenantA();
    TenantRequestScope scope = new TenantRequestScope(registry, new TenantContext());

    String tenantId = scope.callWithSession(session(), Map.of(), () ->
        scope.currentTenant().value());

    assertThat(tenantId).isEqualTo("tenant-a");
  }

  @Test
  @DisplayName("伪造的 tenant_id 请求头被忽略")
  void ignoresSpoofedHeader() {
    TenantRegistry registry = registryWithTenantA();
    TenantRequestScope scope = new TenantRequestScope(registry, new TenantContext());

    String tenantId = scope.callWithSession(
        session(), Map.of("tenant_id", "tenant-b", "X-Tenant-Id", "tenant-b"),
        () -> scope.currentTenant().value());

    assertThat(tenantId).isEqualTo("tenant-a");
  }

  @Test
  @DisplayName("会话所属 Workspace 未注册时拒绝，而不是回落到默认租户")
  void unknownWorkspaceIsRejected() {
    TenantRegistry registry = registryWithTenantA();
    TenantRequestScope scope = new TenantRequestScope(registry, new TenantContext());
    Session unknown = new Session("token", "user-1", "ws-unknown", "ANALYST", "OIDC",
        Instant.now().plusSeconds(600));

    assertThatThrownBy(() -> scope.callWithSession(unknown, Map.of(), () -> "x"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("ws-unknown");
  }

  @Test
  @DisplayName("请求结束后租户上下文被清理")
  void clearsContextAfterRequest() {
    TenantRegistry registry = registryWithTenantA();
    TenantContext context = new TenantContext();
    TenantRequestScope scope = new TenantRequestScope(registry, context);

    scope.callWithSession(session(), Map.of(), () -> "done");

    assertThat(context.current()).isEmpty();
  }

  @Test
  @DisplayName("无会话时安全失败")
  void missingSessionFailsClosed() {
    TenantRequestScope scope =
        new TenantRequestScope(registryWithTenantA(), new TenantContext());

    assertThatThrownBy(() -> scope.callWithSession(null, Map.of(), () -> "x"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
