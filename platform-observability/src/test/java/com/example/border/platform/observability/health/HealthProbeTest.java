package com.example.border.platform.observability.health;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 高可用部署健康检查。
 *
 * <p>验收点：存活与就绪分开；杀掉一个实例后其余实例继续服务；
 * 滚动升级期间不中断。
 */
class HealthProbeTest {

  @Test
  @DisplayName("存活探针只看进程是否活着")
  void liveness() {
    HealthProbe probe = new HealthProbe();

    assertThat(probe.live()).isTrue();
    probe.dependencyUnavailable();
    assertThat(probe.live()).isTrue();
  }

  @Test
  @DisplayName("就绪探针依赖不可用时失败")
  void readiness() {
    HealthProbe probe = new HealthProbe();

    assertThat(probe.ready()).isTrue();
    probe.dependencyUnavailable();
    assertThat(probe.ready()).isFalse();
  }

  @Test
  @DisplayName("实例池剔除不健康实例后仍可服务")
  void instancePoolSurvivesFailure() {
    InstancePool pool = new InstancePool();
    pool.register("i-1");
    pool.register("i-2");
    pool.markUnhealthy("i-1");

    assertThat(pool.anyHealthy()).isPresent();
    assertThat(pool.anyHealthy().orElseThrow()).isEqualTo("i-2");
  }

  @Test
  @DisplayName("最后一个实例宕机时无可用服务")
  void noHealthyInstance() {
    InstancePool pool = new InstancePool();
    pool.register("i-1");
    pool.markUnhealthy("i-1");

    assertThat(pool.anyHealthy()).isEmpty();
  }
}
