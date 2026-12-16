package com.example.border.platform.context.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Context Pipeline 九段。
 *
 * <p>验收点：每段可独立测试；给定任务产出的 Package 只含相关子集；
 * model_version 与 generated_at 齐全。
 */
class ContextPipelineTest {

  @Test
  @DisplayName("九段按顺序执行且每段可独立测试")
  void nineStagesExecuteInOrder() {
    ContextPipeline pipeline = new ContextPipeline();
    ContextRequest request = new ContextRequest(
        "ws-a", "查询高风险客户", "v3", Map.of("customer_id", "C001"));

    ContextPackage result = pipeline.build(request);

    assertThat(result.stages()).containsExactly(
        "TASK_ANALYSIS", "CONTEXT_PLANNING", "SCHEMA_RETRIEVAL", "OBJECT_RETRIEVAL",
        "GRAPH_RETRIEVAL", "RULE_RETRIEVAL", "PERMISSION_FILTERING",
        "EVIDENCE_ASSEMBLY", "PACKAGE_BUILD");
    assertThat(result.modelVersion()).isEqualTo("v3");
    assertThat(result.generatedAt()).isNotNull();
  }

  @Test
  @DisplayName("Package 只含任务相关子集")
  void packageContainsOnlyRelevantSubset() {
    ContextPipeline pipeline = new ContextPipeline();

    ContextPackage result = pipeline.build(new ContextRequest(
        "ws-a", "查询高风险客户", "v3", Map.of("customer_id", "C001")));

    assertThat(result.objects()).extracting("objectType").containsExactly("Customer");
    assertThat(result.objects()).extracting("id").doesNotContain("O-999");
    assertThat(result.rules()).containsExactly("high_risk");
  }

  @Test
  @DisplayName("证据记录来源、规则与指标口径")
  void evidenceIsTraceable() {
    ContextPipeline pipeline = new ContextPipeline();

    ContextPackage result = pipeline.build(new ContextRequest(
        "ws-a", "查询高风险客户", "v3", Map.of("customer_id", "C001")));

    assertThat(result.evidence()).hasSize(2);
    assertThat(result.evidence().get(0).source()).isEqualTo("Customer:C001");
    assertThat(result.evidence().get(1).rule()).isEqualTo("high_risk@v1");
  }

  @Test
  @DisplayName("空任务被拒绝")
  void blankTaskRejected() {
    ContextPipeline pipeline = new ContextPipeline();

    assertThatThrownBy(() -> pipeline.build(new ContextRequest(
        "ws-a", "", "v3", Map.of())))
        .isInstanceOf(ContextPipelineException.class)
        .hasMessageContaining("任务");
  }

  @Test
  @DisplayName("每段可单独执行")
  void singleStageIsExecutable() {
    ContextPipeline pipeline = new ContextPipeline();

    List<String> planned = new ContextPlanningStage().execute(
        new ContextRequest("ws-a", "查询高风险客户", "v3", Map.of()));

    assertThat(planned).contains("Customer");
  }
}
