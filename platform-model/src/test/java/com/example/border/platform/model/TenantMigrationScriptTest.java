package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T2/T3/T4 迁移脚本静态与真实文件验收：可重入、tenant_id 前缀、RLS 安全失败。 */
class TenantMigrationScriptTest {

  private static String migration() {
    try (var input = TenantMigrationScriptTest.class.getClassLoader()
        .getResourceAsStream("migrations/001_tenant_isolation.sql")) {
      if (input == null) {
        throw new IllegalStateException("迁移脚本不存在: migrations/001_tenant_isolation.sql");
      }
      return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    } catch (java.io.IOException e) {
      throw new IllegalStateException("读取迁移脚本失败", e);
    }
  }

  private static final String MIGRATION = migration();

  @Test
  @DisplayName("迁移可重入：IF NOT EXISTS / ON CONFLICT / IF EXISTS 齐全")
  void migrationIsReentrant() {
    assertThat(MIGRATION).contains("CREATE TABLE IF NOT EXISTS");
    assertThat(MIGRATION).contains("ON CONFLICT (name) DO NOTHING");
    assertThat(MIGRATION).contains("ALTER TABLE workspace ADD COLUMN IF NOT EXISTS tenant_id");
    assertThat(MIGRATION).contains("DROP CONSTRAINT IF EXISTS");
    assertThat(MIGRATION).contains("DROP POLICY IF EXISTS");
  }

  @Test
  @DisplayName("回填后 SET NOT NULL，唯一约束以 tenant_id 开头")
  void tenantIdIsBackfilledAndPrefixed() {
    assertThat(MIGRATION).contains("WHERE oi.tenant_id IS NULL");
    assertThat(MIGRATION).contains("ALTER COLUMN tenant_id SET NOT NULL");
    assertThat(MIGRATION).contains("UNIQUE (tenant_id, workspace_id, object_id)");
  }

  @Test
  @DisplayName("RLS 未设置上下文时安全失败")
  void rlsFailsClosedWithoutTenantContext() {
    assertThat(MIGRATION).contains("ENABLE ROW LEVEL SECURITY");
    assertThat(MIGRATION).contains("current_setting('app.tenant_id', true)");
    assertThat(MIGRATION).contains("NULLIF(current_setting('app.tenant_id', true), '')::uuid");
  }
}
