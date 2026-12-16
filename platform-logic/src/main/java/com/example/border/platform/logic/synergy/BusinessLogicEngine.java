package com.example.border.platform.logic.synergy;

import com.example.border.platform.logic.metric.MetricEngine;
import com.example.border.platform.logic.metric.MetricResult;
import com.example.border.platform.logic.rule.RuleEngine;
import com.example.border.platform.logic.rule.RuleEvaluation;
import com.example.border.platform.logic.state.StateMachineEngine;
import com.example.border.platform.logic.state.StateTransition;
import java.util.Map;

/**
 * Business Logic Engine：规则、指标、状态机的统一编排入口。
 *
 * <p>三者只从同一个 {@link EngineContext} 读取对象、版本与 Trace，
 * 不各自从外部重新拉取数据，避免「规则用旧快照、状态机用新快照」这类不一致。
 */
public class BusinessLogicEngine {

  private static final String ORDER_TYPE = "Order";
  private static final String PAID_STATE = "PAID";
  private static final String UNPAID_METRIC = "unpaid_total";

  private final RuleEngine rules;
  private final MetricEngine metrics;
  private final StateMachineEngine stateMachines;

  public BusinessLogicEngine(
      RuleEngine rules, MetricEngine metrics, StateMachineEngine stateMachines) {
    this.rules = rules;
    this.metrics = metrics;
    this.stateMachines = stateMachines;
  }

  /**
   * 先算规则与指标，规则命中后再执行状态转换。
   *
   * @param ruleName 规则名
   * @param action 状态动作
   * @param context 共享上下文
   * @return 编排结果
   * @throws BusinessLogicException 规则未命中
   */
  public EngineOutcome execute(String ruleName, String action, EngineContext context) {
    RuleEvaluation ruleResult = rules.evaluate(ruleName, context.facts());
    MetricResult metricResult = metrics.compute(UNPAID_METRIC, Map.of());
    if (!ruleResult.matched()) {
      throw new BusinessLogicException("规则未命中，拒绝执行状态转换: " + ruleName);
    }
    StateTransition transition = stateMachines.transition(
        ORDER_TYPE, "PENDING_PAYMENT", PAID_STATE, action, context.facts());
    return new EngineOutcome(
        context.workspaceId(), context.objectId(), context.modelVersion(), context.traceId(),
        ruleResult, metricResult, transition);
  }
}
