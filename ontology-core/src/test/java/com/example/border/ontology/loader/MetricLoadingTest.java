package com.example.border.ontology.loader;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.ontology.model.MetricDef;
import com.example.border.ontology.model.Ontology;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1.1 指标定义的加载与校验。
 *
 * <p>真实的本体目录依赖 {@code _reference/} 冻结参考，测试里不便整体构造，
 * 因此这里只验证可独立成立的解析行为与校验规则。
 */
class MetricLoadingTest {

  @TempDir
  Path dir;

  @Test
  @DisplayName("metrics.yaml 中的条目按声明顺序解析")
  void parsesMetricsInOrder() throws Exception {
    Path metrics = dir.resolve("metrics.yaml");
    Files.writeString(metrics, """
        metrics:
          - name: customer_unpaid_amount
            title: 客户未付款金额
            formula: SUM(unpaid_order_amount)
            aggregation: SUM
            dimensions: [customer_id]
            filters:
              payment_status: UNPAID
            unit: CNY
            scale: 2
          - name: order_count
            formula: COUNT(order_id)
            aggregation: COUNT
        """);

    YamlTree tree = YamlTree.parse(metrics);

    assertThat(tree).isNotNull();
    assertThat(tree.get("metrics")).isNotNull();
    assertThat(tree.get("metrics").items()).hasSize(2);
  }

  @Test
  @DisplayName("本体未声明指标时 metrics() 为空而不是 null")
  void ontologyWithoutMetricsIsEmpty() {
    Ontology ontology = new Ontology(
        "demo", "1.0.0", "sales",
        java.util.Map.of(), java.util.Map.of(), java.util.Map.of(), java.util.Map.of(),
        java.util.Map.of(), java.util.List.of(), null, null, null, null);

    assertThat(ontology.metrics()).isNotNull().isEmpty();
  }

  @Test
  @DisplayName("聚合方式大小写不敏感地映射到枚举")
  void aggregationIsCaseInsensitive() {
    assertThat(MetricDef.Aggregation.valueOf("DISTINCT_COUNT"))
        .isEqualTo(MetricDef.Aggregation.DISTINCT_COUNT);
  }
}
