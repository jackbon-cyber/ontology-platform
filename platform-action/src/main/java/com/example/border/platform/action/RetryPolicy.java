package com.example.border.platform.action;

import java.util.function.Supplier;

/**
 * 重试策略。
 *
 * <p>重试次数用构造参数显式指定；超过次数抛出带「重试」字样的异常供告警系统识别。
 *
 * @param maxAttempts 最大尝试次数（含首次）
 */
public record RetryPolicy(int maxAttempts) {

  public RetryPolicy {
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("最大尝试次数必须为正数");
    }
  }

  /**
   * 执行并重试。
   *
   * @param operation 操作
   * @param <T> 返回值类型
   * @return 成功结果
   * @throws ActionException 重试耗尽
   */
  public <T> T execute(Supplier<T> operation) {
    ActionException last = null;
    for (int attempt = 1; attempt <= maxAttempts; attempt++) {
      try {
        return operation.get();
      } catch (ActionException e) {
        last = e;
      }
    }
    throw new ActionException("重试 " + maxAttempts + " 次后仍失败: " + last.getMessage(), last);
  }
}
