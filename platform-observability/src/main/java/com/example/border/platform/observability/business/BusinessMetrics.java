package com.example.border.platform.observability.business;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务可观测性指标。
 *
 * <p>关注「业务是否健康」而非只看 CPU/内存：动作成功率、审批积压、
 * 规则命中分布与上下文构建耗时，都是可以直接定位到一次任务的指标。
 */
public class BusinessMetrics {

  /** 单次动作观测。 */
  public record ActionObservation(
      String traceId, boolean success, long durationMillis, Instant observedAt) {}

  private final List<ActionObservation> actions = new ArrayList<>();
  private final Map<String, Long> ruleHits = new LinkedHashMap<>();
  private final List<Long> contextDurations = new ArrayList<>();
  private int approvalBacklog;
  private long actionSuccesses;

  /** 记录一次动作。 */
  public void recordAction(String traceId, boolean success, long durationMillis) {
    actions.add(new ActionObservation(traceId, success, durationMillis, Instant.now()));
    if (success) {
      actionSuccesses++;
    }
  }

  /** 记录一次审批单创建。 */
  public void recordApproval(boolean pending) {
    if (pending) {
      approvalBacklog++;
    }
  }

  /** 记录审批完成。 */
  public void resolveApproval() {
    if (approvalBacklog > 0) {
      approvalBacklog--;
    }
  }

  /** 记录规则命中。 */
  public void recordRuleHit(String rule) {
    ruleHits.merge(rule, 1L, Long::sum);
  }

  /** 记录上下文构建耗时。 */
  public void recordContextBuild(long durationMillis) {
    contextDurations.add(durationMillis);
  }

  /** 动作成功率。 */
  public double actionSuccessRate() {
    return actions.isEmpty() ? 0.0 : (double) actionSuccesses / actions.size();
  }

  /** 当前审批积压。 */
  public int approvalBacklog() {
    return approvalBacklog;
  }

  /** 规则命中分布。 */
  public Map<String, Long> ruleHitDistribution() {
    return Map.copyOf(ruleHits);
  }

  /** 上下文构建耗时分布。 */
  public List<Long> contextBuildDurations() {
    return List.copyOf(contextDurations);
  }

  /** 按 Trace ID 下钻。 */
  public List<ActionObservation> byTraceId(String traceId) {
    return actions.stream()
        .filter(observation -> observation.traceId().equals(traceId))
        .toList();
  }
}
