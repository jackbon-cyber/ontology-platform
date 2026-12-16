package com.example.border.platform.observability.trace;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 日志中携带的 Trace 上下文。
 *
 * <p>日志框架只认字符串字段，因此把 span 上下文转成扁平 map，
 * 由各日志实现去写入 MDC；这样 observability 模块不绑定具体日志框架。
 *
 * @param traceId Trace ID
 * @param spanId  Span ID
 */
public record TraceLogContext(String traceId, String spanId) {

  /** 构造上下文。 */
  public static TraceLogContext of(String traceId, String spanId) {
    return new TraceLogContext(traceId, spanId);
  }

  /** 转换为日志字段。 */
  public Map<String, String> asMap() {
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("trace_id", traceId);
    fields.put("span_id", spanId);
    return fields;
  }
}
