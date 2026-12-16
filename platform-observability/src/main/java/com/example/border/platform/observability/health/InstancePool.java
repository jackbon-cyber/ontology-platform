package com.example.border.platform.observability.health;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 无状态实例池。
 *
 * <p>实例只注册 id，不持有会话或任务状态；任一实例失败后请求可路由到其他实例。
 * 幂等键由共享存储保证（见 platform-action 的 IdempotencyGate）。
 */
public class InstancePool {

  private final Map<String, Boolean> healthy = new LinkedHashMap<>();

  /** 注册实例。 */
  public void register(String id) {
    healthy.put(id, true);
  }

  /** 标记实例不健康。 */
  public void markUnhealthy(String id) {
    healthy.put(id, false);
  }

  /** 任一健康实例。 */
  public Optional<String> anyHealthy() {
    return healthy.entrySet().stream()
        .filter(Map.Entry::getValue)
        .map(Map.Entry::getKey)
        .findFirst();
  }
}
