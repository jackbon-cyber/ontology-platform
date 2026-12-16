package com.example.border.platform.model.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 模型生命周期状态机。
 *
 * <p>规格要求 `DRAFT → VALIDATING → VALIDATED → PENDING_APPROVAL → APPROVED
 * → PUBLISHED → RUNTIME`，且非法跳转必须被拒绝。状态机写成枚举自己的职责，
 * 而不是散落在服务层的 if 里，这样新增状态时只改一处。
 */
class ModelLifecycleStateTest {

  @Test
  @DisplayName("正向链路逐跳合法")
  void happyPathTransitionsAreAllowed() {
    assertThat(ModelLifecycleState.DRAFT.canTransitionTo(ModelLifecycleState.VALIDATING)).isTrue();
    assertThat(ModelLifecycleState.VALIDATING.canTransitionTo(ModelLifecycleState.VALIDATED)).isTrue();
    assertThat(ModelLifecycleState.VALIDATED.canTransitionTo(ModelLifecycleState.PENDING_APPROVAL)).isTrue();
    assertThat(ModelLifecycleState.PENDING_APPROVAL.canTransitionTo(ModelLifecycleState.APPROVED)).isTrue();
    assertThat(ModelLifecycleState.APPROVED.canTransitionTo(ModelLifecycleState.PUBLISHED)).isTrue();
    assertThat(ModelLifecycleState.PUBLISHED.canTransitionTo(ModelLifecycleState.RUNTIME)).isTrue();
  }

  @Test
  @DisplayName("草稿不能直接发布")
  void draftCannotJumpToPublished() {
    assertThat(ModelLifecycleState.DRAFT.canTransitionTo(ModelLifecycleState.PUBLISHED)).isFalse();

    assertThatThrownBy(() -> ModelLifecycleState.DRAFT.requireTransitionTo(ModelLifecycleState.PUBLISHED))
        .isInstanceOf(IllegalModelTransitionException.class)
        .hasMessageContaining("DRAFT")
        .hasMessageContaining("PUBLISHED");
  }

  @Test
  @DisplayName("校验不通过可退回草稿")
  void validationFailureReturnsToDraft() {
    assertThat(ModelLifecycleState.VALIDATING.canTransitionTo(ModelLifecycleState.DRAFT)).isTrue();
  }

  @Test
  @DisplayName("运行时状态才是可服务的状态")
  void onlyRuntimeServesTraffic() {
    assertThat(ModelLifecycleState.RUNTIME.servable()).isTrue();
    assertThat(ModelLifecycleState.PUBLISHED.servable()).isFalse();
    assertThat(ModelLifecycleState.DRAFT.servable()).isFalse();
  }

  @Test
  @DisplayName("不能跳回自身")
  void selfTransitionIsRejected() {
    for (ModelLifecycleState state : ModelLifecycleState.values()) {
      assertThat(state.canTransitionTo(state)).isFalse();
    }
  }
}
