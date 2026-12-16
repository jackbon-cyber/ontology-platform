package com.example.border.platform.logic.metric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Metric Engine：统一指标口径。
 *
 * <p>验收点：两个调用方得到同一指标值；响应附带定义版本与聚合方式。
 */
class MetricEngineTest {

  @Test
  @DisplayName("两个调用方得到相同指标值")
  void sameValueForDifferentCallers() {
    MetricDefinition definition = MetricDefinition.of(
        "total_amount", "v1", "amount", MetricAggregation.SUM, List.of(), "CNY", 2);
    MetricEngine engine = new MetricEngine(List.of(definition), rows());

    MetricResult first = engine.compute("total_amount", Map.of());
    MetricResult second = engine.compute("total_amount", Map.of());

    assertThat(first.value().compareTo(new BigDecimal("300"))).isZero();
    assertThat(second.value().compareTo(first.value())).isZero();
  }

  @Test
  @DisplayName("响应带定义版本、聚合方式与单位")
  void resultCarriesDefinitionMetadata() {
    MetricDefinition definition = MetricDefinition.of(
        "avg_amount", "v3", "amount", MetricAggregation.AVG, List.of(), "CNY", 2);
    MetricEngine engine = new MetricEngine(List.of(definition), rows());

    MetricResult result = engine.compute("avg_amount", Map.of());

    assertThat(result.definitionVersion()).isEqualTo("v3");
    assertThat(result.aggregation()).isEqualTo(MetricAggregation.AVG);
    assertThat(result.unit()).isEqualTo("CNY");
    assertThat(result.scale()).isEqualTo(2);
  }

  private void assertDecimal(BigDecimal actual, String expected) {
    assertThat(actual.compareTo(new BigDecimal(expected)))
        .as("期望 %s，实际 %s", expected, actual)
        .isZero();
  }

  @Test
  @DisplayName("六种聚合方式")
  void aggregations() {
    assertDecimal(value(MetricAggregation.SUM), "300");
    assertDecimal(value(MetricAggregation.COUNT), "3");
    assertDecimal(value(MetricAggregation.AVG), "100");
    assertDecimal(value(MetricAggregation.MIN), "50");
    assertDecimal(value(MetricAggregation.MAX), "150");
    assertDecimal(value(MetricAggregation.DISTINCT_COUNT), "3");
  }

  private BigDecimal value(MetricAggregation aggregation) {
    MetricDefinition definition = MetricDefinition.of(
        "m", "v1", "amount", aggregation, List.of(), "CNY", 2);
    return new MetricEngine(List.of(definition), rows()).compute("m", Map.of()).value();
  }

  @Test
  @DisplayName("按维度分组")
  void groupByDimension() {
    MetricDefinition definition = MetricDefinition.of(
        "by_region", "v1", "amount", MetricAggregation.SUM, List.of("region"), "CNY", 2);
    MetricEngine engine = new MetricEngine(List.of(definition), rows());

    Map<String, BigDecimal> values = engine.computeByDimension("by_region", Map.of());

    assertDecimal(values.get("EAST"), "150");
    assertDecimal(values.get("WEST"), "150");
  }

  @Test
  @DisplayName("过滤条件生效")
  void filtersApplied() {
    MetricDefinition definition = MetricDefinition.of(
        "filtered", "v1", "amount", MetricAggregation.SUM, List.of(), "CNY", 2)
        .withFilter("region", "EAST");
    MetricEngine engine = new MetricEngine(List.of(definition), rows());

    assertDecimal(engine.compute("filtered", Map.of()).value(), "150");
  }

  @Test
  @DisplayName("公式乘法：金额 × 数量")
  void formulaMultiplication() {
    MetricDefinition definition = MetricDefinition.of(
        "revenue", "v1", "amount", MetricAggregation.SUM, List.of(), "CNY", 2)
        .withFormulaFactor("qty");
    MetricEngine engine = new MetricEngine(List.of(definition), rows());

    assertDecimal(engine.compute("revenue", Map.of()).value(), "700");
  }

  @Test
  @DisplayName("未知指标报错")
  void unknownMetricRejected() {
    MetricEngine engine = new MetricEngine(List.of(), rows());

    assertThatThrownBy(() -> engine.compute("missing", Map.of()))
        .isInstanceOf(MetricException.class)
        .hasMessageContaining("missing");
  }

  @Test
  @DisplayName("无数据时返回零而不是空")
  void emptyDataReturnsZero() {
    MetricDefinition definition = MetricDefinition.of(
        "m", "v1", "amount", MetricAggregation.SUM, List.of(), "CNY", 2);
    MetricEngine engine = new MetricEngine(List.of(definition), List.of());

    assertDecimal(engine.compute("m", Map.of()).value(), "0");
  }

  private List<Map<String, Object>> rows() {
    return List.of(
        row("EAST", "50", "1"),
        row("EAST", "100", "2"),
        row("WEST", "150", "3"));
  }

  private Map<String, Object> row(String region, String amount, String qty) {
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("region", region);
    row.put("amount", new BigDecimal(amount));
    row.put("qty", new BigDecimal(qty));
    return row;
  }
}
