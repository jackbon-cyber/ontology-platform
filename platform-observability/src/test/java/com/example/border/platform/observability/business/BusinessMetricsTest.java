package com.example.border.platform.observability.business;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.observability.business.BusinessMetrics.ActionObservation;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 业务层可观测性。
 *
 * <p>验收点：动作成功率、审批积压、规则命中分布、上下文构建耗时分布；
 * 面板能按 Trace ID 下钻到单次任务。
 */
class BusinessMetricsTest {

  @Test
  @DisplayName("四类业务指标齐全")
  void fourMetricCategories() {
    BusinessMetrics metrics = new BusinessMetrics();
    metrics.recordAction("trace-1", true, 120);
    metrics.recordAction("trace-2", false, 500);
    metrics.recordApproval(true);
    metrics.recordRuleHit("high_risk");
    metrics.recordContextBuild(80);

    assertThat(metrics.actionSuccessRate()).isEqualTo(0.5);
    assertThat(metrics.approvalBacklog()).isEqualTo(1);
    assertThat(metrics.ruleHitDistribution()).containsEntry("high_risk", 1L);
    assertThat(metrics.contextBuildDurations()).containsExactly(80L);
  }

  @Test
  @DisplayName("可按 Trace ID 下钻到单次任务")
  void drillDownByTraceId() {
    BusinessMetrics metrics = new BusinessMetrics();
    metrics.recordAction("trace-1", true, 120);
    metrics.recordAction("trace-2", false, 500);

    List<ActionObservation> found = metrics.byTraceId("trace-1");

    assertThat(found).hasSize(1);
    assertThat(found.get(0).success()).isTrue();
    assertThat(found.get(0).durationMillis()).isEqualTo(120);
  }

  @Test
  @DisplayName("审批通过后积压减少")
  void approvalBacklogDecreases() {
    BusinessMetrics metrics = new BusinessMetrics();
    metrics.recordApproval(true);
    metrics.recordApproval(true);

    assertThat(metrics.approvalBacklog()).isEqualTo(2);
    metrics.resolveApproval();
    assertThat(metrics.approvalBacklog()).isEqualTo(1);
  }
}
