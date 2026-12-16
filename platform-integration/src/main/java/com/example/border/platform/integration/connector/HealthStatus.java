package com.example.border.platform.integration.connector;

/**
 * 数据源健康状态。
 *
 * @param available 是否可用
 * @param reason    不可用原因；可用时为 null
 */
public record HealthStatus(boolean available, String reason) {

  public static HealthStatus healthy() {
    return new HealthStatus(true, null);
  }

  public static HealthStatus unavailable(String reason) {
    return new HealthStatus(false, reason);
  }
}
