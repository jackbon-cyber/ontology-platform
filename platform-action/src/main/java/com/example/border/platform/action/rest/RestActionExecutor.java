package com.example.border.platform.action.rest;

import com.example.border.platform.action.ActionException;
import com.example.border.platform.action.ActionExecutor;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import com.example.border.platform.action.RetryPolicy;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可配置的 REST Action 执行器。
 *
 * <p>URL、方法、鉴权、超时与重试全部来自配置，新增下游不需要改代码。
 * 执行器只负责「调用 + 按状态判定」，审批与结果回查由 ActionEngine 负责。
 */
public class RestActionExecutor implements ActionExecutor {

  private final RestActionConfig config;
  private final RestHttpClient http;
  private final RetryPolicy retry;

  public RestActionExecutor(RestActionConfig config) {
    this(config, defaultHttpClient(config));
  }

  public RestActionExecutor(RestActionConfig config, RestHttpClient http) {
    if (config == null || http == null) {
      throw new IllegalArgumentException("配置与 HTTP 客户端不能为空");
    }
    this.config = config;
    this.http = http;
    this.retry = new RetryPolicy(config.maxAttempts());
  }

  /** 默认基于 JDK HttpClient 的实现。 */
  public static RestHttpClient defaultHttpClient(RestActionConfig config) {
    HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(config.timeoutMillis()))
        .build();
    return (url, method, headers, body, timeoutMillis) -> {
      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
          .timeout(Duration.ofMillis(timeoutMillis));
      headers.forEach(builder::header);
      builder.method(method, HttpRequest.BodyPublishers.ofString(body));
      try {
        HttpResponse<String> response =
            client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new RestHttpResponse(response.statusCode(), response.body());
      } catch (IOException e) {
        throw new ActionException("REST 调用失败: " + url + " —— " + e.getMessage(), e);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new ActionException("REST 调用被中断: " + url, e);
      }
    };
  }

  @Override
  public ActionResult execute(ActionRequest request, Map<String, Object> context) {
    return retry.execute(() -> {
      RestHttpResponse response = http.send(
          config.url(), config.method(), headers(), serialize(request.params()),
          config.timeoutMillis());
      if (response.statusCode() < 200 || response.statusCode() >= 300) {
        throw new ActionException(
            "REST 调用失败: HTTP " + response.statusCode() + " —— " + response.body());
      }
      return new ActionResult(response.body());
    });
  }

  private Map<String, String> headers() {
    Map<String, String> headers = new LinkedHashMap<>();
    headers.put("Content-Type", "application/json");
    if (config.authHeader() != null && config.authValue() != null) {
      headers.put(config.authHeader(), config.authValue());
    }
    return headers;
  }

  /** 最简 JSON 序列化：只支持字符串/数值/布尔，嵌套对象交给调用方展开。 */
  private String serialize(Map<String, Object> params) {
    StringBuilder json = new StringBuilder("{");
    boolean first = true;
    for (Map.Entry<String, Object> entry : params.entrySet()) {
      if (!first) {
        json.append(',');
      }
      first = false;
      json.append('"').append(entry.getKey()).append("\":");
      Object value = entry.getValue();
      if (value instanceof Number || value instanceof Boolean) {
        json.append(value);
      } else {
        json.append('"').append(String.valueOf(value).replace("\"", "\\\"")).append('"');
      }
    }
    return json.append('}').toString();
  }
}
