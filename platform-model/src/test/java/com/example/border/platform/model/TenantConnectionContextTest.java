package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T3.2 与 T4.1：连接级租户上下文、跨租户访问矩阵。 */
class TenantConnectionContextTest {

  @Test
  @DisplayName("连接级上下文只在事务作用域内设置 SET LOCAL")
  void setsLocalTenantOnConnection() {
    List<String> statements = new ArrayList<>();
    TenantConnectionContext context = new TenantConnectionContext(statements::add);

    context.runInTransaction(
        TenantId.of("11111111-1111-1111-1111-111111111111"),
        context::applyToCurrentTransaction);

    assertThat(statements)
        .containsExactly("SET LOCAL app.tenant_id = '11111111-1111-1111-1111-111111111111'");
    assertThat(statements).allSatisfy(sql -> assertThat(sql).startsWith("SET LOCAL"));
    assertThat(context.executedStatements()).isEqualTo(statements);
  }

  @Test
  @DisplayName("无租户时拒绝进入事务作用域")
  void refusesWithoutTenant() {
    TenantConnectionContext context = new TenantConnectionContext(sql -> { });

    assertThatThrownBy(() -> context.runInTransaction(null, () -> { }))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("事务外调用设置上下文时安全失败")
  void refusesOutsideTransaction() {
    TenantConnectionContext context = new TenantConnectionContext(sql -> { });

    assertThatThrownBy(context::applyToCurrentTransaction)
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("租户事务作用域");
  }

  @Test
  @DisplayName("跨租户访问矩阵：每个入口都无法取得其他租户的数据")
  void crossTenantMatrixBlocksEveryEntryPoint() {
    TenantRegistry registry = new TenantRegistry();
    Tenant tenantA = registry.register("tenant-a", "Tenant A");
    Tenant tenantB = registry.register("tenant-b", "Tenant B");
    registry.createWorkspace("ws-a", tenantA.id());
    registry.createWorkspace("ws-b", tenantB.id());

    TenantIsolationMatrix matrix = new TenantIsolationMatrix(registry);
    matrix.write(tenantA.id(), "ws-a", "customer-1", Map.of("name", "A 的客户"));
    matrix.write(tenantB.id(), "ws-b", "customer-2", Map.of("name", "B 的客户"));

    for (String entryPoint : TenantIsolationMatrix.ENTRY_POINTS) {
      assertThat(matrix.read(entryPoint, tenantA.id(), "ws-a", "customer-1"))
          .as("%s 入口应能读到自己租户的数据", entryPoint)
          .isPresent();
      assertThat(matrix.read(entryPoint, tenantA.id(), "ws-b", "customer-2"))
          .as("%s 入口不得返回其他租户的数据", entryPoint)
          .isEmpty();
    }
  }

  @Test
  @DisplayName("写入时租户与 Workspace 归属不符被拒绝")
  void writeRejectsMismatchedTenant() {
    TenantRegistry registry = new TenantRegistry();
    Tenant tenantA = registry.register("tenant-a", "Tenant A");
    registry.createWorkspace("ws-a", tenantA.id());
    TenantIsolationMatrix matrix = new TenantIsolationMatrix(registry);

    assertThatThrownBy(() ->
        matrix.write(TenantId.of("tenant-b"), "ws-a", "customer-1", Map.of("name", "x")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("未提供租户的入口安全失败")
  void missingTenantFailsClosed() {
    TenantIsolationMatrix matrix = new TenantIsolationMatrix(new TenantRegistry());

    assertThatThrownBy(() -> matrix.read("API", null, "ws-a", "customer-1"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
