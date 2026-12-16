package com.example.border.platform.context.pipeline;

import java.util.List;

/**
 * Context Planning 阶段：从任务分析出需要的对象类型。
 *
 * <p>独立成类便于单独测试，也便于后续替换为 LLM 规划器而不影响流水线。
 */
public class ContextPlanningStage {

  /** 高风险任务需要客户对象。 */
  public static final String HIGH_RISK_OBJECT = "Customer";

  /** 根据任务规划对象类型。 */
  public List<String> execute(ContextRequest request) {
    if (request.task() == null || request.task().isBlank()) {
      throw new ContextPipelineException("任务描述不能为空");
    }
    if (request.task().contains("风险") || request.task().contains("客户")) {
      return List.of(HIGH_RISK_OBJECT);
    }
    return List.of();
  }
}
