package com.example.border.platform.logic.synergy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.logic.metric.MetricAggregation;
import com.example.border.platform.logic.metric.MetricDefinition;
import com.example.border.platform.logic.metric.MetricEngine;
import com.example.border.platform.logic.rule.RuleDefinition;
import com.example.border.platform.logic.rule.RuleDefinitions;
import com.example.border.platform.logic.rule.RuleEngine;
import com.example.border.platform.logic.state.StateMachineDefinition;
import com.example.border.platform.logic.state.StateMachineEngine;
import com.example.border.platform.logic.state.TransitionDefinition;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 三引擎协同。
 *
 * <p>验收点：状态转换触发规则时，二者使用同一对象实例与模型版本，
 * 记录于同一 Trace。
 */
class BusinessLogicEngineTest {

  @Test
  @DisplayName("共享对象实例与模型版本，并记录同一 Trace")
  void sharedContextAndTrace() {
    BusinessLogicEngine engine = engine();

    EngineContext context = new EngineContext(
        "ws-a", "Customer/1", "model-v3", "trace-99",
        Map.of("overdue_days", 45, "unpaid_amount", 12000, "credit_level", "LOW"));
    EngineOutcome outcome = engine.execute("high_risk", "pay", context);

    assertThat(outcome.modelVersion()).isEqualTo("model-v3");
    assertThat(outcome.traceId()).isEqualTo("trace-99");
    assertThat(outcome.objectId()).isEqualTo("Customer/1");
    assertThat(outcome.ruleResult().matched()).isTrue();
    assertThat(outcome.stateTransition().to()).isEqualTo("PAID");
    assertThat(outcome.metricResult().value().compareTo(new BigDecimal("12000"))).isZero();
  }

  @Test
  @DisplayName("模型版本变化时上下文随之变化，不串版本")
  void modelVersionIsPartOfContext() {
    BusinessLogicEngine engine = engine();
    EngineContext first = new EngineContext(
        "ws-a", "Customer/1", "v1", "t1",
        Map.of("overdue_days", 45, "unpaid_amount", 12000, "credit_level", "LOW"));
    EngineContext second = new EngineContext(
        "ws-a", "Customer/1", "v2", "t2",
        Map.of("overdue_days", 45, "unpaid_amount", 12000, "credit_level", "LOW"));

    assertThat(engine.execute("high_risk", "pay", first).modelVersion()).isEqualTo("v1");
    assertThat(engine.execute("high_risk", "pay", second).modelVersion()).isEqualTo("v2");
  }

  @Test
  @DisplayName("规则未命中时拒绝转换")
  void ruleMissBlocksTransition() {
    BusinessLogicEngine engine = engine();
    EngineContext context = new EngineContext(
        "ws-a", "Customer/1", "v1", "t1",
        Map.of("overdue_days", 1, "unpaid_amount", 10, "credit_level", "GOOD"));

    assertThatThrownBy(() -> engine.execute("high_risk", "pay", context))
        .isInstanceOf(BusinessLogicException.class)
        .hasMessageContaining("规则未命中");
  }

  private BusinessLogicEngine engine() {
    RuleDefinition rule = RuleDefinitions.parse(
        "high_risk", "v1",
        "(overdue_days > 30 AND unpaid_amount >= 10000) OR credit_level = 'LOW'",
        "HIGH");
    MetricDefinition metric = MetricDefinition.of(
        "unpaid_total", "v1", "unpaid_amount", MetricAggregation.SUM, List.of(), "CNY", 2);
    Map<String, Object> row = new LinkedHashMap<>(Map.of(
        "overdue_days", 45, "unpaid_amount", 12000, "credit_level", "LOW"));
    StateMachineDefinition machine = new StateMachineDefinition(
        "Order", "PENDING_PAYMENT",
        List.of(new TransitionDefinition("pay", "PENDING_PAYMENT", "PAID", Set.of())));

    return new BusinessLogicEngine(
        new RuleEngine(List.of(rule)),
        new MetricEngine(List.of(metric), List.of(row)),
        new StateMachineEngine(List.of(machine)));
  }
}
