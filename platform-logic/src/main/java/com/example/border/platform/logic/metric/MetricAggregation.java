package com.example.border.platform.logic.metric;

/** 聚合方式。 */
public enum MetricAggregation {
  /** 不聚合，取首行。 */
  NONE,
  /** 求和。 */
  SUM,
  /** 计数。 */
  COUNT,
  /** 均值。 */
  AVG,
  /** 最小值。 */
  MIN,
  /** 最大值。 */
  MAX,
  /** 去重计数。 */
  DISTINCT_COUNT
}
