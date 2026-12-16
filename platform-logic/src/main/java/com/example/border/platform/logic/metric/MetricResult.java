package com.example.border.platform.logic.metric;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 指标结果。
 *
 * <p>附带定义版本与聚合方式，避免两个调用方「同名不同口径」却无法察觉。
 *
 * @param metricName 指标名
 * @param definitionVersion 定义版本
 * @param aggregation 聚合方式
 * @param value 值
 * @param unit 单位
 * @param scale 精度
 */
public record MetricResult(
    String metricName,
    String definitionVersion,
    MetricAggregation aggregation,
    BigDecimal value,
    String unit,
    int scale) {

  public static MetricResult of(MetricDefinition definition, BigDecimal value) {
    int scale = definition.aggregation() == MetricAggregation.COUNT
        || definition.aggregation() == MetricAggregation.DISTINCT_COUNT
        ? 0 : definition.scale();
    return new MetricResult(
        definition.name(), definition.version(), definition.aggregation(),
        value.setScale(scale, RoundingMode.HALF_UP),
        definition.unit(), scale);
  }
}
