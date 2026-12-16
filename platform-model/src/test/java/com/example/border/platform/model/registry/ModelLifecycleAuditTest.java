package com.example.border.platform.model.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.model.WorkspaceId;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 模型生命周期状态机的审计要求。
 *
 * <p>规格要求：{@code DRAFT} 直接到 {@code PUBLISHED} 被拒绝，且每次状态转换写入审计。
 */
class ModelLifecycleAuditTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  private final InMemoryModelRegistry registry = new InMemoryModelRegistry();

  @Test
  @DisplayName("每次合法转换都留下一条审计记录")
  void everyTransitionIsAudited() {
    registry.register(WORKSPACE, "1.0.0", Map.of());
    registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.VALIDATING, "alice", "提交校验");
    registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.VALIDATED, "system", "校验通过");

    assertThat(registry.auditTrail(WORKSPACE, "1.0.0"))
        .extracting(ModelAuditEntry::to)
        .containsExactly(ModelLifecycleState.VALIDATING, ModelLifecycleState.VALIDATED);
  }

  @Test
  @DisplayName("审计记录同时保留 from 与 to，可还原完整链路")
  void auditKeepsBothEnds() {
    registry.register(WORKSPACE, "1.0.0", Map.of());
    registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.VALIDATING, "alice", "提交校验");

    ModelAuditEntry entry = registry.auditTrail(WORKSPACE, "1.0.0").get(0);
    assertThat(entry.from()).isEqualTo(ModelLifecycleState.DRAFT);
    assertThat(entry.to()).isEqualTo(ModelLifecycleState.VALIDATING);
    assertThat(entry.operator()).isEqualTo("alice");
    assertThat(entry.reason()).isEqualTo("提交校验");
    assertThat(entry.at()).isNotNull();
  }

  @Test
  @DisplayName("被拒绝的跳转不写审计（只有既成事实才入账）")
  void rejectedTransitionIsNotAudited() {
    registry.register(WORKSPACE, "1.0.0", Map.of());

    assertThatThrownBy(() ->
        registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.PUBLISHED))
        .isInstanceOf(IllegalModelTransitionException.class);

    assertThat(registry.auditTrail(WORKSPACE, "1.0.0")).isEmpty();
  }

  @Test
  @DisplayName("审计按 Workspace 隔离")
  void auditIsWorkspaceScoped() {
    registry.register(WORKSPACE, "1.0.0", Map.of());
    registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.VALIDATING);

    assertThat(registry.auditTrail(WorkspaceId.of("ws-b"))).isEmpty();
  }

  @Test
  @DisplayName("未指定操作者时记为 system")
  void defaultsOperatorToSystem() {
    registry.register(WORKSPACE, "1.0.0", Map.of());
    registry.transition(WORKSPACE, "1.0.0", ModelLifecycleState.VALIDATING);

    assertThat(registry.auditTrail(WORKSPACE, "1.0.0").get(0).operator()).isEqualTo("system");
  }
}
