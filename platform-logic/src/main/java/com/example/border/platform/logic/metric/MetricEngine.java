package com.example.border.platform.logic.metric;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Metric Engine：同一份定义 + 同一份数据必然得到同一结果。
 *
 * <p>使用 BigDecimal 而非 double：金额类指标不能容忍浮点误差。
 */
public class MetricEngine {

  private final Map<String, MetricDefinition> definitions = new LinkedHashMap<>();
  private final List<Map<String, Object>> rows;

  public MetricEngine(List<MetricDefinition> definitions, List<Map<String, Object>> rows) {
    for (MetricDefinition definition : definitions) {
      this.definitions.put(definition.name(), definition);
    }
    this.rows = List.copyOf(rows);
  }

  /**
   * 计算指标。
   *
   * @param name 指标名
   * @param parameters 运行时参数（预留）
   * @return 指标结果
   * @throws MetricException 指标不存在
   */
  public MetricResult compute(String name, Map<String, Object> parameters) {
    MetricDefinition definition = require(name);
    List<Map<String, Object>> selected = select(definition, Map.of());
    BigDecimal value = aggregate(definition, selected);
    return MetricResult.of(definition, value);
  }

  /**
   * 按维度计算。
   *
   * @param name 指标名
   * @param parameters 运行时参数（预留）
   * @return 维度值 → 指标值
   */
  public Map<String, BigDecimal> computeByDimension(
      String name, Map<String, Object> parameters) {
    MetricDefinition definition = require(name);
    Map<String, List<Map<String, Object>>> groups = new LinkedHashMap<>();
    for (Map<String, Object> row : select(definition, parameters)) {
      String key = String.valueOf(row.getOrDefault(definition.dimensions().get(0), ""));
      groups.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(row);
    }
    Map<String, BigDecimal> result = new LinkedHashMap<>();
    groups.forEach((key, group) -> result.put(key, aggregate(definition, group)));
    return result;
  }

  private MetricDefinition require(String name) {
    MetricDefinition definition = definitions.get(name);
    if (definition == null) {
      throw new MetricException("指标不存在: " + name);
    }
    return definition;
  }

  private List<Map<String, Object>> select(
      MetricDefinition definition, Map<String, Object> parameters) {
    return rows.stream()
        .filter(row -> definition.filters().entrySet().stream()
            .allMatch(entry -> String.valueOf(row.get(entry.getKey()))
                .equals(entry.getValue())))
        .toList();
  }

  private BigDecimal aggregate(
      MetricDefinition definition, List<Map<String, Object>> selected) {
    List<BigDecimal> values = selected.stream()
        .map(row -> row.get(definition.field()))
        .filter(java.util.Objects::nonNull)
        .map(this::number)
        .toList();
    BigDecimal result = switch (definition.aggregation()) {
      case COUNT -> BigDecimal.valueOf(selected.size());
      case DISTINCT_COUNT -> BigDecimal.valueOf(new LinkedHashSet<>(values).size());
      case NONE -> values.isEmpty() ? BigDecimal.ZERO : values.get(0);
      case SUM -> values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
      case MIN -> values.stream().min(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
      case MAX -> values.stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
      case AVG -> values.isEmpty() ? BigDecimal.ZERO : values.stream()
          .reduce(BigDecimal.ZERO, BigDecimal::add)
          .divide(BigDecimal.valueOf(values.size()), 8, RoundingMode.HALF_UP);
    };
    if (definition.formulaFactor() != null) {
      // 公式按行计算再求和：SUM(amount * qty) ≠ SUM(amount) * SUM(qty)。
      BigDecimal multiplied = BigDecimal.ZERO;
      for (Map<String, Object> row : selected) {
        Object base = row.get(definition.field());
        Object factor = row.get(definition.formulaFactor());
        if (base != null && factor != null) {
          multiplied = multiplied.add(number(base).multiply(number(factor)));
        }
      }
      result = multiplied;
    }
    return result;
  }

  private BigDecimal number(Object value) {
    if (value instanceof BigDecimal decimal) {
      return decimal;
    }
    if (value instanceof Number number) {
      return BigDecimal.valueOf(number.doubleValue());
    }
    try {
      return new BigDecimal(String.valueOf(value));
    } catch (NumberFormatException e) {
      throw new MetricException("指标字段不是数值: " + value, e);
    }
  }
}
