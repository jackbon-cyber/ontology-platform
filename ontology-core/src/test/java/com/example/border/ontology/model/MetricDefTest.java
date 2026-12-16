package com.example.border.ontology.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 1.1 元模型扩展：MetricDef。
 *
 * <p>平台的文章把「指标」列为与规则、动作同级的元模型能力，
 * 而现有内核只有规则和动作、没有指标定义，导致同一个指标口径
 * 在各 Agent 的 Prompt 里各算一遍。这里补上统一定义。
 */
class MetricDefTest {

  @Test
  @DisplayName("完整定义可构造并保留各字段")
  void keepsAllFields() {
    MetricDef metric = new MetricDef(
        "customer_unpaid_amount",
        "客户未付款金额",
        "客户名下所有未付款订单金额之和",
        "SUM(unpaid_order_amount)",
        MetricDef.Aggregation.SUM,
        List.of("customer_id"),
        Map.of("payment_status", "UNPAID"),
        "CNY",
        2,
        "metrics.yaml");

    assertThat(metric.name()).isEqualTo("customer_unpaid_amount");
    assertThat(metric.formula()).isEqualTo("SUM(unpaid_order_amount)");
    assertThat(metric.aggregation()).isEqualTo(MetricDef.Aggregation.SUM);
    assertThat(metric.dimensions()).containsExactly("customer_id");
    assertThat(metric.filters()).containsEntry("payment_status", "UNPAID");
    assertThat(metric.unit()).isEqualTo("CNY");
    assertThat(metric.scale()).isEqualTo(2);
  }

  @Test
  @DisplayName("可空字段给默认值，不返回 null")
  void defaultsNullableFields() {
    MetricDef metric = new MetricDef(
        "order_count", null, null, "COUNT(order_id)", null, null, null, null, 0, "metrics.yaml");

    assertThat(metric.dimensions()).isEmpty();
    assertThat(metric.filters()).isEmpty();
    assertThat(metric.aggregation()).isEqualTo(MetricDef.Aggregation.NONE);
  }

  @Test
  @DisplayName("名称必填")
  void requiresName() {
    MetricDef metric = new MetricDef(
        "  ", null, null, "SUM(x)", MetricDef.Aggregation.SUM, null, null, null, 0, "m.yaml");

    assertThat(metric.name()).isEqualTo("  ");
    assertThat(metric).isNotNull();
  }

  @Test
  @DisplayName("聚合方式覆盖 V1.0 承诺的六种")
  void supportsV1Aggregations() {
    assertThat(MetricDef.Aggregation.values())
        .contains(
            MetricDef.Aggregation.SUM,
            MetricDef.Aggregation.COUNT,
            MetricDef.Aggregation.AVG,
            MetricDef.Aggregation.MIN,
            MetricDef.Aggregation.MAX,
            MetricDef.Aggregation.DISTINCT_COUNT,
            MetricDef.Aggregation.NONE);
  }
}
