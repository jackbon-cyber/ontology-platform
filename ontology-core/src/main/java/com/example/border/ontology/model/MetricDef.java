package com.example.border.ontology.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 业务指标定义。
 *
 * <p>指标与规则、动作同级：规则回答「是否满足条件」，动作回答「能做什么」，
 * 而指标回答「这个数字是多少、口径是什么」。同一个指标若在多个 Agent 的
 * Prompt 里各算一遍，口径迟早不一致，所以它必须是本体里的一等定义。
 *
 * <p>可空性逐字段说明：
 *
 * <ul>
 *   <li>{@code name} —— 必填（指标的唯一标识）。
 *   <li>{@code title} / {@code description} / {@code unit} —— 可空（纯说明）。
 *   <li>{@code formula} —— 必填，计算表达式。
 *   <li>{@code aggregation} —— 可空；缺省为 {@link Aggregation#NONE}。
 *   <li>{@code dimensions} / {@code filters} —— 永不为 null；缺省为空。
 *   <li>{@code scale} —— 小数位数，缺省 0。
 *   <li>{@code sourceFile} —— 必填，所属 YAML 文件。
 * </ul>
 */
public record MetricDef(
    String name,
    String title,
    String description,
    String formula,
    Aggregation aggregation,
    List<String> dimensions,
    Map<String, String> filters,
    String unit,
    int scale,
    String sourceFile) {

  /** 聚合方式。V1.0 至少支持前六种。 */
  public enum Aggregation {
    /** 不聚合，按公式直接计算。 */
    NONE,
    SUM,
    COUNT,
    AVG,
    MIN,
    MAX,
    DISTINCT_COUNT
  }

  public MetricDef {
    aggregation = aggregation == null ? Aggregation.NONE : aggregation;
    dimensions = dimensions == null ? List.of() : List.copyOf(dimensions);
    filters = filters == null ? Map.of() : copyOrdered(filters);
  }

  private static Map<String, String> copyOrdered(Map<String, String> source) {
    if (source.isEmpty()) {
      return Map.of();
    }
    return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(source));
  }
}
