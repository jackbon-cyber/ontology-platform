package com.example.border.platform.action.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.action.ActionException;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 可配置的 REST 调用执行器。
 *
 * <p>验收点：URL、方法、鉴权、超时、重试均可配置；失败按策略处理。
 */
class RestActionExecutorTest {

  @Test
  @DisplayName("配置携带 URL、方法、鉴权、超时与重试")
  void configuration() {
    RestActionConfig config = new RestActionConfig(
        "https://api.example.com/orders", "POST", "Authorization", "Bearer t-1", 3000, 3);

    assertThat(config.url()).isEqualTo("https://api.example.com/orders");
    assertThat(config.method()).isEqualTo("POST");
    assertThat(config.authHeader()).isEqualTo("Authorization");
    assertThat(config.authValue()).isEqualTo("Bearer t-1");
    assertThat(config.timeoutMillis()).isEqualTo(3000);
    assertThat(config.maxAttempts()).isEqualTo(3);
  }

  @Test
  @DisplayName("执行器把请求参数传给 REST 调用")
  void executorPassesParameters() {
    RestActionConfig config = new RestActionConfig(
        "https://api.example.com/orders", "POST", null, null, 1000, 1);
    RecordHttp http = new RecordHttp(new RestHttpResponse(200, "ok"));
    RestActionExecutor executor = new RestActionExecutor(config, http);

    ActionResult result = executor.execute(
        new ActionRequest("create_order", "key-1", Map.of("amount", 100)), Map.of());

    assertThat(result.value()).isEqualTo("ok");
    assertThat(http.url).isEqualTo(config.url());
    assertThat(http.method).isEqualTo("POST");
    assertThat(http.body).contains("amount");
  }

  @Test
  @DisplayName("HTTP 失败按策略处理")
  void httpFailureHandled() {
    RestActionConfig config = new RestActionConfig(
        "https://api.example.com/orders", "POST", null, null, 1000, 1);
    RecordHttp http = new RecordHttp(new RestHttpResponse(500, "boom"));
    RestActionExecutor executor = new RestActionExecutor(config, http);

    assertThatThrownBy(() -> executor.execute(
        new ActionRequest("create_order", "key-1", Map.of()), Map.of()))
        .isInstanceOf(ActionException.class)
        .hasMessageContaining("500");
  }

  @Test
  @DisplayName("鉴权头被附加")
  void authHeaderAttached() {
    RestActionConfig config = new RestActionConfig(
        "https://api.example.com/orders", "POST", "X-Key", "secret", 1000, 1);
    RecordHttp http = new RecordHttp(new RestHttpResponse(200, "ok"));

    new RestActionExecutor(config, http).execute(
        new ActionRequest("create_order", "key-1", Map.of()), Map.of());

    assertThat(http.headers).containsEntry("X-Key", "secret");
  }

  /** 记录调用的 HTTP 桩。 */
  private static final class RecordHttp implements RestHttpClient {
    private final RestHttpResponse response;
    private String url;
    private String method;
    private String body;
    private Map<String, String> headers = Map.of();

    private RecordHttp(RestHttpResponse response) {
      this.response = response;
    }

    @Override
    public RestHttpResponse send(
        String url, String method, Map<String, String> headers, String body, int timeoutMillis) {
      this.url = url;
      this.method = method;
      this.headers = new LinkedHashMap<>(headers);
      this.body = body;
      return response;
    }
  }
}
