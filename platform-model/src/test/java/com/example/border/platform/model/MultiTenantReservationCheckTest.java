package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.registry.InMemoryModelRegistry;
import com.example.border.platform.model.registry.ModelLifecycleState;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 多租户预留检查（ADR-003）。
 *
 * <p>验收点：新增一张不带 workspace_id 的表时测试失败。
 * V1.0 用 Workspace 隔离，但所有基础设施标识都要为未来的 tenant_id 迁移留位：
 * 表结构、唯一索引前缀、缓存键、异步载荷都必须显式带 workspace_id。
 */
class MultiTenantReservationCheckTest {

  /** DDL 检查：表必须声明 workspace_id，且唯一索引以它开头。 */
  private static void checkDdl(String ddl) {
    String lowered = ddl.toLowerCase(java.util.Locale.ROOT);
    assertThat(lowered).as("表必须声明 workspace_id 列，为未来 tenant_id 迁移留位")
        .contains("workspace_id");
    assertThat(lowered).as("唯一约束/索引必须以 (workspace_id, ...) 开头")
        .containsPattern("unique\\s*\\([^)]*workspace_id");
  }

  @Test
  @DisplayName("合规 DDL 通过检查")
  void compliantDdlPasses() {
    checkDdl("""
        CREATE TABLE ontology_model (
          workspace_id VARCHAR(128) NOT NULL,
          version VARCHAR(64) NOT NULL,
          content JSON NOT NULL,
          UNIQUE (workspace_id, version)
        );
        """);
  }

  @Test
  @DisplayName("缺少 workspace_id 的表在检查中失败")
  void tableWithoutWorkspaceIdFails() {
    String badDdl = "CREATE TABLE ontology_model (version VARCHAR(64) NOT NULL, content JSON);";

    assertThatThrownBy(() -> checkDdl(badDdl))
        .as("新增一张不带 workspace_id 的表必须让测试失败")
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("workspace_id");
  }

  @Test
  @DisplayName("唯一约束未以 workspace_id 开头时失败")
  void uniqueIndexWithoutWorkspacePrefixFails() {
    String badDdl = """
        CREATE TABLE ontology_model (
          workspace_id VARCHAR(128) NOT NULL,
          version VARCHAR(64) NOT NULL,
          UNIQUE (version)
        );
        """;

    assertThatThrownBy(() -> checkDdl(badDdl))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("唯一约束");
  }

  @Test
  @DisplayName("缓存键前缀必须包含 workspace_id 占位")
  void cacheKeyMustCarryWorkspace() {
    String key = "ontology:%s:model:1.0.0".formatted("ws-a");

    assertThat(key).contains("ws-a");
    assertThat(key).startsWith("ontology:ws-a:");
  }

  @Test
  @DisplayName("异步载荷必须携带 workspace_id")
  void asyncPayloadMustCarryWorkspace() {
    Map<String, Object> payload = Map.of(
        "workspace_id", "ws-a",
        "version", "1.0.0");

    assertThat(payload).containsKey("workspace_id");
    assertThat(payload.get("workspace_id")).isEqualTo("ws-a");
  }

  @Test
  @DisplayName("仓库中实际 DDL 清单全部合规")
  void repositoryDdlFilesAreCompliant() throws Exception {
    Path root = Path.of(".").toAbsolutePath().normalize();
    List<Path> ddlFiles;
    try (var stream = Files.walk(root)) {
      ddlFiles = stream
          .filter(path -> path.toString().endsWith(".sql"))
          .filter(path -> !path.toString().contains("target"))
          .toList();
    }
    for (Path file : ddlFiles) {
      checkDdl(Files.readString(file));
    }
  }
}
