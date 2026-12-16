package com.example.border.platform.logic.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Rule Engine（受限表达式）。
 *
 * <p>验收点：overdue_days=45、unpaid_amount=12000 命中高风险规则并记录各中间值；
 * 引用不存在属性保存即失败；脚本片段被拒绝。
 */
class RuleEngineTest {

  @Test
  @DisplayName("命中高风险规则并记录中间值")
  void evaluatesHighRiskRuleWithIntermediateValues() {
    RuleDefinition rule = RuleDefinitions.parse(
        "high_risk", "v1",
        "(overdue_days > 30 AND unpaid_amount >= 10000) OR credit_level = 'LOW'",
        "HIGH");
    RuleEngine engine = new RuleEngine(List.of(rule));

    Map<String, Object> facts = new LinkedHashMap<>();
    facts.put("overdue_days", 45);
    facts.put("unpaid_amount", 12000);
    facts.put("credit_level", "GOOD");

    RuleEvaluation result = engine.evaluate("high_risk", facts);

    assertThat(result.matched()).isTrue();
    assertThat(result.output()).isEqualTo("HIGH");
    assertThat(result.trace()).containsKeys("overdue_days > 30", "unpaid_amount >= 10000");
    assertThat(result.definitionVersion()).isEqualTo("v1");
  }

  @Test
  @DisplayName("AND 优先级高于 OR")
  void andPrecedesOr() {
    RuleDefinition rule = RuleDefinitions.parse(
        "priority", "v1", "a = 1 OR b = 2 AND c = 3", "YES");
    RuleEngine engine = new RuleEngine(List.of(rule));

    assertThat(engine.evaluate("priority", Map.of("a", 0, "b", 2, "c", 3)).matched()).isTrue();
    assertThat(engine.evaluate("priority", Map.of("a", 0, "b", 2, "c", 0)).matched()).isFalse();
  }

  @Test
  @DisplayName("引用不存在属性在保存时即失败")
  void unknownPropertyRejectedAtDefinitionTime() {
    assertThatThrownBy(() -> RuleDefinitions.parse(
        "bad", "v1", "unknown_field > 10", "YES", java.util.Set.of("known_field")))
        .isInstanceOf(RuleDefinitionException.class)
        .hasMessageContaining("unknown_field");
  }

  @Test
  @DisplayName("脚本片段被拒绝")
  void scriptSnippetRejected() {
    assertThatThrownBy(() -> RuleDefinitions.parse(
        "script", "v1", "Runtime.getRuntime().exec('rm -rf /')", "YES"))
        .isInstanceOf(RuleDefinitionException.class);
  }

  @Test
  @DisplayName("算术比较与括号")
  void arithmeticComparison() {
    RuleDefinition rule = RuleDefinitions.parse(
        "sum", "v1", "(amount * qty) > 100", "YES");
    RuleEngine engine = new RuleEngine(List.of(rule));

    assertThat(engine.evaluate("sum", Map.of("amount", 30, "qty", 4)).matched()).isTrue();
    assertThat(engine.evaluate("sum", Map.of("amount", 10, "qty", 4)).matched()).isFalse();
  }

  @Test
  @DisplayName("未定义规则报错")
  void unknownRuleRejected() {
    RuleEngine engine = new RuleEngine(List.of());

    assertThatThrownBy(() -> engine.evaluate("missing", Map.of()))
        .isInstanceOf(RuleDefinitionException.class)
        .hasMessageContaining("missing");
  }

  @Test
  @DisplayName("缺属性视为不匹配而不是异常")
  void missingFactIsFalse() {
    RuleDefinition rule = RuleDefinitions.parse("r", "v1", "a = 1", "YES");
    RuleEngine engine = new RuleEngine(List.of(rule));

    assertThat(engine.evaluate("r", Map.of()).matched()).isFalse();
  }

  @Test
  @DisplayName("同一规则版本化后返回对应版本")
  void versionedRules() {
    RuleDefinition oldRule = RuleDefinitions.parse("r", "v1", "a = 1", "OLD");
    RuleDefinition newRule = RuleDefinitions.parse("r", "v2", "a = 2", "NEW");

    assertThat(new RuleEngine(List.of(oldRule)).evaluate("r", Map.of("a", 1)).output())
        .isEqualTo("OLD");
    assertThat(new RuleEngine(List.of(newRule)).evaluate("r", Map.of("a", 2)).output())
        .isEqualTo("NEW");
  }
}
