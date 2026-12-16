package com.example.border.platform.logic.synergy;

import com.example.border.platform.logic.metric.MetricResult;
import com.example.border.platform.logic.rule.RuleEvaluation;
import com.example.border.platform.logic.state.StateTransition;

/**
 * 编排结果。
 *
 * @param workspaceId Workspace
 * @param objectId 对象 id
 * @param modelVersion 模型版本
 * @param traceId Trace ID
 * @param ruleResult 规则结果
 * @param metricResult 指标结果
 * @param stateTransition 状态转换
 */
public record EngineOutcome(
    String workspaceId,
    String objectId,
    String modelVersion,
    String traceId,
    RuleEvaluation ruleResult,
    MetricResult metricResult,
    StateTransition stateTransition) {
}
