package com.example.border.ontology.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 1.1 元模型扩展：Ontology 接纳 MetricDef 且保持向后兼容。
 *
 * <p>ADR-001 规定元模型「只增不改」：新增字段必须是可选的，
 * 并且旧的构造方式（不带指标）必须继续可用，否则脚手架与新平台会同时中断。
 */
class OntologyMetricCompatibilityTest {

  @Test
  @DisplayName("旧的构造签名仍可用，指标为空列表")
  void oldConstructorStillWorks() {
    Ontology ontology = new Ontology(
        "demo", "1.0.0", "sales",
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
        null, null, null, null);

    assertThat(ontology.metrics()).isEmpty();
  }

  @Test
  @DisplayName("新构造签名能携带指标")
  void newConstructorCarriesMetrics() {
    MetricDef metric = new MetricDef(
        "order_count", null, null, "COUNT(order_id)",
        MetricDef.Aggregation.COUNT, null, null, null, 0, "metrics.yaml");

    Ontology ontology = new Ontology(
        "demo", "1.0.0", "sales",
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
        null, null, null, null,
        List.of(metric));

    assertThat(ontology.metrics()).extracting(MetricDef::name).containsExactly("order_count");
  }

  @Test
  @DisplayName("指标列表不可变，防止调用方改到本体快照")
  void metricsAreImmutable() {
    Ontology ontology = new Ontology(
        "demo", "1.0.0", "sales",
        Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
        null, null, null, null,
        List.of(new MetricDef("m", null, null, "SUM(x)",
            MetricDef.Aggregation.SUM, null, null, null, 0, "metrics.yaml")));

    assertThat(ontology.metrics()).isUnmodifiable();
  }
}
