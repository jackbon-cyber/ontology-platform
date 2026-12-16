package com.example.border.platform.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 请求级 Workspace 上下文。
 *
 * <p>用栈而不是单值：一次请求里可能嵌套访问（例如任务内部又调用了别的用例），
 * 嵌套结束后必须恢复外层，而不能把外层一并清掉。
 *
 * <p><b>安全失败</b>：没有上下文时 {@link #requireCurrent()} 直接抛异常，绝不返回
 * 「无过滤条件」。隔离的正确失败方式是拒绝，不是放行。
 *
 * <p>本类用 {@link ThreadLocal} 承载，作用域一定在 {@code finally} 中清理，
 * 保证异常路径下也不会把上下文残留给线程池里的下一个请求。
 */
public final class WorkspaceContext {

  private final ThreadLocal<Deque<WorkspaceId>> holder =
      ThreadLocal.withInitial(ArrayDeque::new);

  /**
   * 在指定 Workspace 作用域内执行。
   *
   * @param workspace 作用域内的 Workspace
   * @param body      要执行的动作
   * @param <T>       返回值类型
   * @return 动作的返回值
   */
  public <T> T callInWorkspace(WorkspaceId workspace, Supplier<T> body) {
    Deque<WorkspaceId> stack = holder.get();
    stack.push(workspace);
    try {
      return body.get();
    } finally {
      stack.pop();
      if (stack.isEmpty()) {
        holder.remove();
      }
    }
  }

  /**
   * 在指定 Workspace 作用域内执行无返回值的动作。
   *
   * @param workspace 作用域内的 Workspace
   * @param body      要执行的动作
   */
  public void runInWorkspace(WorkspaceId workspace, Runnable body) {
    callInWorkspace(workspace, () -> {
      body.run();
      return null;
    });
  }

  /**
   * 当前 Workspace，若不在任何作用域内则为空。
   *
   * @return 当前 Workspace
   */
  public Optional<WorkspaceId> current() {
    Deque<WorkspaceId> stack = holder.get();
    return stack.isEmpty() ? Optional.empty() : Optional.of(stack.peek());
  }

  /**
   * 当前 Workspace，缺失时抛异常。
   *
   * <p>仓储层必须调用它，从而在缺少上下文时失败，而不是查出一堆跨 Workspace 的数据。
   *
   * @return 当前 Workspace
   * @throws IllegalStateException 当不在任何 Workspace 作用域内
   */
  public WorkspaceId requireCurrent() {
    return current().orElseThrow(
        () -> new IllegalStateException("当前线程不在任何 Workspace 上下文中，拒绝执行查询"));
  }
}
