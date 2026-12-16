package com.example.border.platform.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 请求级租户上下文。
 *
 * <p>与 WorkspaceContext 一样使用栈，支持一次请求内的嵌套作用域；
 * 没有上下文时拒绝执行，绝不退化成“查全部租户”。
 */
public final class TenantContext {

  private final ThreadLocal<Deque<TenantId>> holder = ThreadLocal.withInitial(ArrayDeque::new);

  /** 在指定租户作用域内执行并返回结果。 */
  public <T> T callInTenant(TenantId tenant, Supplier<T> body) {
    Deque<TenantId> stack = holder.get();
    stack.push(tenant);
    try {
      return body.get();
    } finally {
      stack.pop();
      if (stack.isEmpty()) {
        holder.remove();
      }
    }
  }

  /** 在指定租户作用域内执行。 */
  public void runInTenant(TenantId tenant, Runnable body) {
    callInTenant(tenant, () -> {
      body.run();
      return null;
    });
  }

  /** 当前租户；不在上下文中时为空。 */
  public Optional<TenantId> current() {
    Deque<TenantId> stack = holder.get();
    return stack.isEmpty() ? Optional.empty() : Optional.of(stack.peek());
  }

  /** 当前租户；缺失时安全失败。 */
  public TenantId requireCurrent() {
    return current().orElseThrow(
        () -> new IllegalStateException("当前线程不在任何租户上下文中，拒绝执行跨租户查询"));
  }
}
