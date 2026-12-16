package com.example.border.platform.model.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.WorkspaceId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 模型版本仓库：不可变快照、回滚、草稿不可被运行时读取。
 *
 * <p>关键不变量来自规格：
 * 1. 每次发布生成不可变快照；
 * 2. 运行时只加载已发布（RUNTIME）版本；
 * 3. 可回滚到任一历史稳定版本；
 * 4. Workspace 之间互不可见。
 */
class InMemoryModelRegistryTest {

  private static final WorkspaceId WORKSPACE_A = WorkspaceId.of("ws-a");
  private static final WorkspaceId WORKSPACE_B = WorkspaceId.of("ws-b");

  private final InMemoryModelRegistry registry = new InMemoryModelRegistry();

  /**
   * 把某版本沿合法链路推进到 RUNTIME。
   *
   * <p>测试里不能直接跳到 RUNTIME：状态机就是要拦住这种跳转，
   * 所以这里老老实实逐跳走一遍，顺带也验证了整条链路。
   */
  private void activate(WorkspaceId workspace, String version) {
    for (ModelLifecycleState state : java.util.List.of(
        ModelLifecycleState.VALIDATING,
        ModelLifecycleState.VALIDATED,
        ModelLifecycleState.PENDING_APPROVAL,
        ModelLifecycleState.APPROVED,
        ModelLifecycleState.PUBLISHED,
        ModelLifecycleState.RUNTIME)) {
      registry.transition(workspace, version, state);
    }
  }

  @Test
  @DisplayName("发布后运行时能读到该版本")
  void publishedVersionIsServable() {
    ModelVersion version = registry.register(WORKSPACE_A, "1.0.0", Map.of("Customer", "v1"));
    activate(WORKSPACE_A, version.version());

    assertThat(registry.servable(WORKSPACE_A).map(ModelVersion::version)).contains("1.0.0");
  }

  @Test
  @DisplayName("草稿不可被运行时读取，错误里带状态与可选版本")
  void draftIsNotServable() {
    registry.register(WORKSPACE_A, "1.0.0", Map.of());
    registry.register(WORKSPACE_A, "1.1.0", Map.of());

    assertThatThrownBy(() -> registry.requireServable(WORKSPACE_A))
        .isInstanceOf(ModelNotServableException.class)
        .hasMessageContaining("DRAFT")
        .hasMessageContaining("1.0.0")
        .hasMessageContaining("1.1.0");
  }

  @Test
  @DisplayName("快照不可变：返回的模型内容改不动")
  void snapshotIsImmutable() {
    ModelVersion version = registry.register(WORKSPACE_A, "1.0.0", Map.of("Customer", "v1"));

    assertThatThrownBy(() -> version.content().put("Customer", "hacked"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName("回滚到历史版本后，运行时切回旧版本")
  void rollbackSwitchesServableVersion() {
    activate(WORKSPACE_A, registry.register(WORKSPACE_A, "1.0.0", Map.of("Customer", "v1")).version());
    activate(WORKSPACE_A, registry.register(WORKSPACE_A, "1.1.0", Map.of("Customer", "v2")).version());

    assertThat(registry.servable(WORKSPACE_A).map(ModelVersion::version)).contains("1.1.0");

    registry.rollback(WORKSPACE_A, "1.0.0");

    assertThat(registry.servable(WORKSPACE_A).map(ModelVersion::version)).contains("1.0.0");
    assertThat(registry.servable(WORKSPACE_A).map(v -> v.content().get("Customer"))).contains("v1");
  }

  @Test
  @DisplayName("同名版本不能重复注册")
  void duplicateVersionIsRejected() {
    registry.register(WORKSPACE_A, "1.0.0", Map.of());

    assertThatThrownBy(() -> registry.register(WORKSPACE_A, "1.0.0", Map.of()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("1.0.0");
  }

  @Test
  @DisplayName("Workspace 之间互不可见")
  void workspacesAreIsolated() {
    activate(WORKSPACE_A, registry.register(WORKSPACE_A, "1.0.0", Map.of("Customer", "v1")).version());

    assertThat(registry.versions(WORKSPACE_B)).isEmpty();
    assertThat(registry.servable(WORKSPACE_B)).isEmpty();
  }

  @Test
  @DisplayName("回滚到不存在的版本要报错")
  void rollbackToUnknownVersionFails() {
    registry.register(WORKSPACE_A, "1.0.0", Map.of());

    assertThatThrownBy(() -> registry.rollback(WORKSPACE_A, "9.9.9"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("9.9.9");
  }

  @Test
  @DisplayName("版本列表按注册顺序返回")
  void versionsKeepRegistrationOrder() {
    registry.register(WORKSPACE_A, "1.0.0", Map.of());
    registry.register(WORKSPACE_A, "1.1.0", Map.of());
    registry.register(WORKSPACE_A, "1.2.0", Map.of());

    assertThat(registry.versions(WORKSPACE_A)).isEqualTo(List.of("1.0.0", "1.1.0", "1.2.0"));
  }
}
