package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 0.2 Workspace 隔离底座的行为契约。
 *
 * <p>这些测试描述的是「隔离必须由底座保证，而不是靠每个调用方自觉」，
 * 所以失败路径（未设置上下文、跨 Workspace 访问）与成功路径同等重要。
 */
class WorkspaceContextTest {

  @Nested
  @DisplayName("上下文设置")
  class ContextSetup {

    @Test
    @DisplayName("在作用域内可读到当前 Workspace")
    void readsCurrentWorkspaceInScope() {
      WorkspaceContext context = new WorkspaceContext();
      WorkspaceId workspace = WorkspaceId.of("ws-sales");

      context.runInWorkspace(workspace, () ->
          assertThat(context.current()).contains(workspace));
    }

    @Test
    @DisplayName("作用域结束后上下文被清除，不会泄漏到下一次请求")
    void clearsAfterScope() {
      WorkspaceContext context = new WorkspaceContext();
      context.runInWorkspace(WorkspaceId.of("ws-a"), () -> { });

      assertThat(context.current()).isEmpty();
    }

    @Test
    @DisplayName("嵌套作用域结束后恢复外层，而不是清空")
    void restoresOuterScopeAfterNested() {
      WorkspaceContext context = new WorkspaceContext();
      WorkspaceId outer = WorkspaceId.of("ws-outer");
      WorkspaceId inner = WorkspaceId.of("ws-inner");

      context.runInWorkspace(outer, () -> {
        context.runInWorkspace(inner, () ->
            assertThat(context.current()).contains(inner));
        assertThat(context.current()).contains(outer);
      });
    }

    @Test
    @DisplayName("异常抛出时上下文同样被清除")
    void clearsEvenWhenScopeThrows() {
      WorkspaceContext context = new WorkspaceContext();

      assertThatThrownBy(() -> context.runInWorkspace(WorkspaceId.of("ws-a"), () -> {
        throw new IllegalStateException("boom");
      })).isInstanceOf(IllegalStateException.class);

      assertThat(context.current()).isEmpty();
    }
  }

  @Nested
  @DisplayName("安全失败")
  class FailClosed {

    @Test
    @DisplayName("没有上下文时要求 Workspace 直接拒绝，而不是返回空条件")
    void requireWithoutContextFails() {
      WorkspaceContext context = new WorkspaceContext();

      assertThatThrownBy(context::requireCurrent)
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("Workspace");
    }

    @Test
    @DisplayName("空标识被拒绝")
    void rejectsBlankWorkspaceId() {
      assertThatThrownBy(() -> WorkspaceId.of("  "))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
