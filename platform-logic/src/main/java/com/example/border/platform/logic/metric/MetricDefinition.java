package com.example.border.platform.logic.metric;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 指标定义。
 *
 * @param name 指标名
 * @param version 定义版本
 * @param field 字段
 * @param aggregation 聚合方式
 * @param dimensions 分组维度
 * @param unit 单位
 * @param scale 精度
 */
public record MetricDefinition(
    String name,
    String version,
    String field,
    MetricAggregation aggregation,
    List<String> dimensions,
    String unit,
    int scale,
    Map<String, String> filters,
    String formulaFactor) {

  public MetricDefinition {
    dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
    filters = filters == null ? Map.of() : Map.copyOf(filters);
  }

  /** 创建指标。 */
  public static MetricDefinition of(
      String name, String version, String field, MetricAggregation aggregation,
      List<String> dimensions, String unit, int scale) {
    return new MetricDefinition(
        name, version, field, aggregation, dimensions, unit, scale, Map.of(), null);
  }

  /** 增加等值过滤条件。 */
  public MetricDefinition withFilter(String key, String value) {
    Map<String, String> updated = new LinkedHashMap<>(filters);
    updated.put(key, value);
    return new MetricDefinition(
        name, version, field, aggregation, dimensions, unit, scale, updated, formulaFactor);
  }

  /** 设置公式因子：聚合值 × 该字段之和。 */
  public MetricDefinition withFormulaFactor(String factor) {
    return new MetricDefinition(
        name, version, field, aggregation, dimensions, unit, scale, filters, factor);
  }
}
