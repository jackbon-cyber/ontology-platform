package com.example.border.platform.observability.trace;

import static org.assertj.core.api.Assertions.assertThat;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 统一 Trace ID 串联全链路。
 *
 * <p>验收点：一次请求的所有日志共享同一 Trace ID；外部 HTTP 调用自动创建子 span。
 * 用内存 exporter 读取真实 span 数据，不依赖任何后端采集系统或测试专用构件。
 */
class TraceContextTest {

  /** 收集已结束 span 的导出器。 */
  private static final class CollectingExporter implements SpanExporter {
    private final List<SpanData> spans = new ArrayList<>();

    @Override
    public CompletableResultCode export(Collection<SpanData> collection) {
      spans.addAll(collection);
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode flush() {
      return CompletableResultCode.ofSuccess();
    }

    @Override
    public CompletableResultCode shutdown() {
      return CompletableResultCode.ofSuccess();
    }
  }

  private record Fixture(Tracer tracer, CollectingExporter exporter) {}

  private Fixture tracer() {
    CollectingExporter exporter = new CollectingExporter();
    SdkTracerProvider provider = SdkTracerProvider.builder()
        .addSpanProcessor(SimpleSpanProcessor.create(exporter))
        .build();
    // 持有 provider 引用防止被 GC；span 结束时会同步走 SimpleSpanProcessor 导出。
    OpenTelemetrySdk.builder().setTracerProvider(provider).build();
    return new Fixture(provider.get("ontology-platform"), exporter);
  }

  @Test
  @DisplayName("整条链路共享同一 Trace ID")
  void sameTraceIdAcrossLayers() {
    Fixture fixture = tracer();

    Span root = fixture.tracer().spanBuilder("api.request").startSpan();
    String traceId = root.getSpanContext().getTraceId();
    Span runtimeSpan;
    try (Scope ignored = root.makeCurrent()) {
      runtimeSpan = fixture.tracer().spanBuilder("runtime.query").startSpan();
      try (Scope ignored2 = runtimeSpan.makeCurrent()) {
        Span logicSpan = fixture.tracer().spanBuilder("logic.rule").startSpan();
        assertThat(logicSpan.getSpanContext().getTraceId()).isEqualTo(traceId);
        assertThat(runtimeSpan.getSpanContext().getTraceId()).isEqualTo(traceId);
        logicSpan.end();
      }
      runtimeSpan.end();
    }
    root.end();

    assertThat(fixture.exporter().spans).hasSize(3);
    assertThat(fixture.exporter().spans.stream()
        .map(SpanData::getTraceId).distinct().toList()).containsExactly(traceId);
  }

  @Test
  @DisplayName("Trace 上下文跨线程传递")
  void contextPropagatesAcrossThreads() throws Exception {
    Fixture fixture = tracer();
    Span root = fixture.tracer().spanBuilder("api.request").startSpan();
    Context captured = Context.current().with(root);
    String traceId = root.getSpanContext().getTraceId();

    Thread worker = new Thread(() -> {
      try (Scope ignored = captured.makeCurrent()) {
        Span child = fixture.tracer().spanBuilder("action.execute").startSpan();
        assertThat(child.getSpanContext().getTraceId()).isEqualTo(traceId);
        child.end();
      }
    });
    worker.start();
    worker.join();
    root.end();

    assertThat(fixture.exporter().spans).hasSize(2);
  }

  @Test
  @DisplayName("未显式开启 span 时也有合法上下文包装")
  void validContextWithoutSpan() {
    assertThat(Context.current()).isNotNull();
  }

  @Test
  @DisplayName("日志 MDC 携带 Trace ID")
  void logContextCarriesTraceId() {
    TraceLogContext context = TraceLogContext.of("trace-123", "span-456");

    assertThat(context.traceId()).isEqualTo("trace-123");
    assertThat(context.spanId()).isEqualTo("span-456");
    assertThat(context.asMap()).containsEntry("trace_id", "trace-123");
  }

  @Test
  @DisplayName("日志 MDC 同时携带 trace、tenant 与 workspace")
  void logContextCarriesTenantAndWorkspace() {
    TraceLogContext context =
        TraceLogContext.of("trace-123", "span-456", "tenant-a", "ws-a");

    assertThat(context.asMap())
        .containsEntry("trace_id", "trace-123")
        .containsEntry("tenant_id", "tenant-a")
        .containsEntry("workspace_id", "ws-a");
  }

  @Test
  @DisplayName("未提供租户时不输出空字段")
  void logContextOmitsMissingTenant() {
    assertThat(TraceLogContext.of("t", "s").asMap())
        .doesNotContainKeys("tenant_id", "workspace_id");
  }

  @Test
  @DisplayName("包装器在传播上下文的同时返回值")
  void wrapperPropagatesContextAndReturnsValue() {
    Fixture fixture = tracer();
    TraceContextPropagator propagator = new TraceContextPropagator(fixture.tracer());

    String result = propagator.inSpan("api.request", (Supplier<String>) () -> "ok");

    assertThat(result).isEqualTo("ok");
    assertThat(fixture.exporter().spans).hasSize(1);
    assertThat(fixture.exporter().spans.get(0).getName()).isEqualTo("api.request");
  }

  @Test
  @DisplayName("外部 HTTP 调用创建子 span")
  void externalHttpCallCreatesChildSpan() {
    Fixture fixture = tracer();

    new TraceContextPropagator(fixture.tracer()).withExternalCall("action.rest", () -> {
      Span current = Span.current();
      assertThat(current.getSpanContext().isValid()).isTrue();
      assertThat(current.getSpanContext().getTraceId()).hasSize(32);
    });

    List<String> names = fixture.exporter().spans.stream().map(SpanData::getName).toList();
    assertThat(names).contains("action.rest");
  }
}
