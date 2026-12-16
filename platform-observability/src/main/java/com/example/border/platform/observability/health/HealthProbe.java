package com.example.border.platform.observability.health;

/**
 * 存活探针：只判断进程是否活着。
 *
 * <p>依赖不可用时不应该杀进程——重启并不能修复数据库故障，
 * 只会让故障扩散成滚动重启风暴。
 */
public class HealthProbe {

  private boolean dependencyAvailable = true;

  /** 标记外部依赖不可用。 */
  public void dependencyUnavailable() {
    dependencyAvailable = false;
  }

  /** 是否存活。 */
  public boolean live() {
    return true;
  }

  /** 是否就绪（可以接流量）。 */
  public boolean ready() {
    return dependencyAvailable;
  }
}
