package com.example.border.platform.context.pipeline;

import java.util.Map;

/** 上下文构建请求。 */
public record ContextRequest(
    String workspaceId, String task, String modelVersion, Map<String, Object> parameters) {

  public ContextRequest {
    if (workspaceId == null || workspaceId.isBlank()) {
      throw new IllegalArgumentException("Workspace 不能为空");
    }
    if (modelVersion == null || modelVersion.isBlank()) {
      throw new IllegalArgumentException("模型版本不能为空");
    }
    parameters = parameters == null ? Map.of() : Map.copyOf(parameters);
  }
}
