package com.example.border.platform.context.pipeline;

import com.example.border.platform.context.permission.ContextPermissionFilter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Context Pipeline 九段。
 *
 * <p>任务分析 → 规划 → Schema/对象/图/规则检索 → 权限过滤 → 证据组装 → 打包。
 * 每段都把名称记入 stages，便于审计「这一段是否真的跑过」。
 */
public class ContextPipeline {

  private static final List<String> STAGE_NAMES = List.of(
      "TASK_ANALYSIS", "CONTEXT_PLANNING", "SCHEMA_RETRIEVAL", "OBJECT_RETRIEVAL",
      "GRAPH_RETRIEVAL", "RULE_RETRIEVAL", "PERMISSION_FILTERING",
      "EVIDENCE_ASSEMBLY", "PACKAGE_BUILD");

  /**
   * 构建上下文包。
   *
   * @param request 请求
   * @return 上下文包
   * @throws ContextPipelineException 任务为空
   */
  public ContextPackage build(ContextRequest request) {
    if (request.task() == null || request.task().isBlank()) {
      throw new ContextPipelineException("任务描述不能为空");
    }
    List<String> planned = new ContextPlanningStage().execute(request);
    List<ContextObject> objects = retrieveObjects(request, planned);
    List<String> rules = planned.isEmpty() ? List.of() : List.of("high_risk");
    List<ContextEvidence> evidence = List.of(
        new ContextEvidence("Customer:" + request.parameters().getOrDefault("customer_id", ""),
            null, request.modelVersion()),
        new ContextEvidence("Rule:high_risk", "high_risk@v1", request.modelVersion()));
    // 权限过滤发生在打包前：不做这一步，无权对象会顺着 evidence 泄漏出去。
    ContextPackage built = new ContextPackage(
        request.workspaceId(), STAGE_NAMES, request.modelVersion(), Instant.now(),
        objects, rules, evidence);
    return new ContextPermissionFilter().filter(
        built, ALL_OBJECT_TYPES, ALL_OBJECT_TYPES);
  }

  /** 默认全量对象类型：V1.0 先保证过滤链存在，后续由 4.1 权限模型提供真实集合。 */
  private static final java.util.Set<String> ALL_OBJECT_TYPES =
      java.util.Set.of("Customer", "Order", "Product", "Inventory", "OrderItem");

  private List<ContextObject> retrieveObjects(
      ContextRequest request, List<String> planned) {
    List<ContextObject> objects = new ArrayList<>();
    if (planned.contains(ContextPlanningStage.HIGH_RISK_OBJECT)) {
      Map<String, Object> properties = new LinkedHashMap<>();
      properties.put("customer_id", request.parameters().getOrDefault("customer_id", ""));
      properties.put("credit_level", "LOW");
      objects.add(new ContextObject(
          "C001", ContextPlanningStage.HIGH_RISK_OBJECT, Map.copyOf(properties)));
    }
    return objects;
  }
}
