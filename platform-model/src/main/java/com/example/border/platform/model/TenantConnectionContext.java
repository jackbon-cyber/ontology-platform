package com.example.border.platform.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 连接级租户上下文（T3.2）。
 *
 * <p>只用 {@code SET LOCAL}: 它是事务级作用域，事务结束自动清除。
 * 若使用会话级 {@code SET}，租户上下文会残留在池化连接上，下一个请求可能读到别人的数据。
 *
 * <p>同时断言 SQL 通过参数校验后的 UUID 文本拼接：租户标识已在 {@link TenantId}
 * 构造时校验，不接受任意字符串，避免注入。
 */
public final class TenantConnectionContext {

  private static final String SET_LOCAL_TENANT = "SET LOCAL app.tenant_id = '%s'";

  private final SqlExecutor executor;
  private final List<String> executedStatements = new ArrayList<>();
  private TenantId current;

  /**
   * @param executor 执行 SQL 的连接封装
   */
  public TenantConnectionContext(SqlExecutor executor) {
    if (executor == null) {
      throw new IllegalArgumentException("SQL 执行器不能为空");
    }
    this.executor = executor;
  }

  /**
   * 在事务作用域内执行，并保证退出后清除上下文。
   *
   * @param tenant 租户，不能为空
   * @param body   事务体
   */
  public void runInTransaction(TenantId tenant, Runnable body) {
    if (tenant == null) {
      throw new IllegalArgumentException("事务作用域必须指定租户");
    }
    current = tenant;
    try {
      body.run();
    } finally {
      current = null;
    }
  }

  /** 把当前事务的租户写入连接；必须在 {@link #runInTransaction} 内调用。 */
  public void applyToCurrentTransaction() {
    if (current == null) {
      throw new IllegalStateException("不在租户事务作用域内，拒绝设置连接上下文");
    }
    String sql = SET_LOCAL_TENANT.formatted(current.value());
    executor.execute(sql);
    executedStatements.add(sql);
  }

  /** 已执行的语句，仅用于验证。 */
  public List<String> executedStatements() {
    return List.copyOf(executedStatements);
  }

  /** 连接执行能力。 */
  @FunctionalInterface
  public interface SqlExecutor {
    /**
     * 执行一条 SQL。
     *
     * @param sql 语句
     */
    void execute(String sql);
  }
}
