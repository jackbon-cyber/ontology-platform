package com.example.border.platform.logic.synergy;

import java.util.Map;

/**
 * 三引擎共享执行上下文。
 *
 * <p>同一个对象实例、同一个模型版本、同一个 Trace ID 贯穿规则、指标与状态机。
 *
 * @param workspaceId Workspace
 * @param objectId 对象 id
 * @param modelVersion 模型版本
 * @param traceId Trace ID
 * @param facts 事实集合
 */
public record EngineContext(
    String workspaceId,
    String objectId,
    String modelVersion,
    String traceId,
    Map<String, Object> facts) {

  public EngineContext {
    if (workspaceId == null || workspaceId.isBlank()) {
      throw new IllegalArgumentException("Workspace 不能为空");
    }
    if (objectId == null || objectId.isBlank()) {
      throw new IllegalArgumentException("对象 id 不能为空");
    }
    if (modelVersion == null || modelVersion.isBlank()) {
      throw new IllegalArgumentException("模型版本不能为空");
    }
    if (traceId == null || traceId.isBlank()) {
      throw new IllegalArgumentException("Trace ID 不能为空");
    }
    facts = facts == null ? Map.of() : Map.copyOf(facts);
  }
}
