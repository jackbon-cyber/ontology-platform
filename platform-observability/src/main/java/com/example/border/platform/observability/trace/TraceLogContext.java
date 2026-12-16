package com.example.border.platform.observability.trace;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 日志中携带的 Trace 上下文。
 *
 * <p>日志框架只认字符串字段，因此把 span 上下文与租户维度转成扁平 map，
 * 由各日志实现去写入 MDC；这样 observability 模块不绑定具体日志框架。
 *
 * <p>tenant_id 与 workspace_id 与 trace 一起输出，排查时才能区分「是同一个请求」还是「同一租户的不同请求」。
 *
 * @param traceId      Trace ID
 * @param spanId       Span ID
 * @param tenantId     租户标识，可为空
 * @param workspaceId  Workspace 标识，可为空
 */
public record TraceLogContext(
    String traceId, String spanId, String tenantId, String workspaceId) {

  /** 构造不带租户维度的上下文（向后兼容）。 */
  public static TraceLogContext of(String traceId, String spanId) {
    return new TraceLogContext(traceId, spanId, null, null);
  }

  /** 构造带租户维度的上下文。 */
  public static TraceLogContext of(
      String traceId, String spanId, String tenantId, String workspaceId) {
    return new TraceLogContext(traceId, spanId, tenantId, workspaceId);
  }

  /** 转换为日志字段。 */
  public Map<String, String> asMap() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("trace_id", traceId);
    fields.put("span_id", spanId);
    if (tenantId != null) {
      fields.put("tenant_id", tenantId);
    }
    if (workspaceId != null) {
      fields.put("workspace_id", workspaceId);
    }
    return fields;
  }
}
