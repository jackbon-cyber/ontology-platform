package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T2.3 租户基础设施标识测试：缓存、异步载荷、日志上下文均强制携带 tenant_id。 */
class TenantScopedKeysTest {

  private static final TenantId TENANT = TenantId.of("tenant-a");
  private static final TenantId OTHER_TENANT = TenantId.of("tenant-b");
  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  @Test
  @DisplayName("不同租户的缓存键不同")
  void cacheKeysDifferByTenant() {
    String first = TenantScopedKeys.cacheKey(TENANT, WORKSPACE, "model:1");
    String second = TenantScopedKeys.cacheKey(OTHER_TENANT, WORKSPACE, "model:1");

    assertThat(first).isNotEqualTo(second);
    assertThat(first).startsWith("ontology:tenant-a:ws-a:");
  }

  @Test
  @DisplayName("异步载荷中的伪造 tenant_id 被服务端值覆盖")
  void asyncPayloadCannotBeSpoofed() {
    Map<String, Object> payload = TenantScopedKeys.asyncPayload(
        TENANT, WORKSPACE, Map.of("tenant_id", "attacker", "version", "1.0.0"));

    assertThat(payload).containsEntry("tenant_id", "tenant-a");
    assertThat(payload).containsEntry("workspace_id", "ws-a");
    assertThat(payload).containsEntry("version", "1.0.0");
  }

  @Test
  @DisplayName("日志上下文同时携带 tenant_id、workspace_id 与 trace_id")
  void logContextContainsAllScopes() {
    Map<String, String> context = TenantScopedKeys.logContext(TENANT, WORKSPACE, "trace-1");

    assertThat(context).containsEntry("tenant_id", "tenant-a")
        .containsEntry("workspace_id", "ws-a")
        .containsEntry("trace_id", "trace-1");
  }
}
