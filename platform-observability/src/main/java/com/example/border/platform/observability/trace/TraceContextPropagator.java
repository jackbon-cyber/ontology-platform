package com.example.border.platform.observability.trace;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import java.util.function.Supplier;

/**
 * Trace 上下文传播工具：API → Runtime → Logic → Action → 外部调用。
 *
 * <p>把「开启 span、设为当前、确保结束」三段样板收进一个方法，
 * 避免某个分支忘了 {@code end()} 导致 span 永远不落地。
 */
public class TraceContextPropagator {

  private final Tracer tracer;

  public TraceContextPropagator(Tracer tracer) {
    if (tracer == null) {
      throw new IllegalArgumentException("Tracer 不能为空");
    }
    this.tracer = tracer;
  }

  /**
   * 在 span 内执行一段代码。
   *
   * @param name 操作名
   * @param body 代码
   * @param <T>  返回值类型
   * @return 代码返回值
   */
  public <T> T inSpan(String name, Supplier<T> body) {
    Span span = tracer.spanBuilder(name).startSpan();
    try (Scope ignored = span.makeCurrent()) {
      return body.get();
    } finally {
      span.end();
    }
  }

  /**
   * 执行外部调用，自动创建子 span。
   *
   * <p>外部 HTTP 调用是链路故障的高发点，单独给一个语义明确的方法，
   * 便于在监控里按「外部依赖」聚合耗时。
   *
   * @param name 外部调用名
   * @param body 调用代码
   */
  public void withExternalCall(String name, Runnable body) {
    inSpan(name, () -> {
      body.run();
      return null;
    });
  }

  /** 当前 span 的日志上下文。 */
  public TraceLogContext currentLogContext() {
    Span current = Span.current();
    return new TraceLogContext(
        current.getSpanContext().getTraceId(),
        current.getSpanContext().getSpanId(),
        null,
        null);
  }

  /**
   * 带租户维度的日志上下文。
   *
   * @param tenantId    租户标识
   * @param workspaceId Workspace 标识
   * @return 日志字段
   */
  public TraceLogContext currentLogContext(String tenantId, String workspaceId) {
    Span current = Span.current();
    return new TraceLogContext(
        current.getSpanContext().getTraceId(),
        current.getSpanContext().getSpanId(),
        tenantId,
        workspaceId);
  }
}
