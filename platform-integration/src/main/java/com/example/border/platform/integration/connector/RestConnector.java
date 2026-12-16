package com.example.border.platform.integration.connector;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * REST API 连接器。
 *
 * <p>只用 JDK 自带的 {@link HttpClient}，不引入第三方 HTTP 客户端。
 * 真正发请求的部分通过 {@link HttpFetcher} 注入：测试可用内存实现，
 * 生产环境用 {@link #defaultFetcher(RestConnectorConfig)}。
 *
 * <p>分页偏移换算成页码（{@code page = offset / pageSize + 1}），
 * 因为绝大多数 REST 端点用页码而非行偏移。
 */
public class RestConnector implements OntologyConnector {

  private final RestConnectorConfig config;
  private final HttpFetcher fetcher;
  private boolean connected;

  public RestConnector(RestConnectorConfig config) {
    this(config, defaultFetcher(config));
  }

  /** 使用自定义请求执行器，便于测试与特殊鉴权。 */
  public RestConnector(RestConnectorConfig config, HttpFetcher fetcher) {
    if (config == null || fetcher == null) {
      throw new IllegalArgumentException("配置与请求执行器不能为空");
    }
    this.config = config;
    this.fetcher = fetcher;
  }

  /** 使用 JDK HttpClient 的默认执行器。 */
  public static HttpFetcher defaultFetcher(RestConnectorConfig config) {
    HttpClient client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(config.timeoutMillis()))
        .build();
    return request -> {
      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(request.url()))
          .timeout(Duration.ofMillis(config.timeoutMillis()));
      request.headers().forEach(builder::header);
      builder.method(request.method(), request.body() == null
          ? HttpRequest.BodyPublishers.noBody()
          : HttpRequest.BodyPublishers.ofString(request.body()));
      try {
        HttpResponse<String> response =
            client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        return new RestResponse(response.statusCode(), response.body());
      } catch (HttpTimeoutException e) {
        throw new ConnectorException("请求超时: " + request.url(), e);
      } catch (IOException e) {
        throw new ConnectorException("网络错误: " + request.url() + " —— " + e.getMessage(), e);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new ConnectorException("请求被中断: " + request.url(), e);
      }
    };
  }

  @Override
  public void connect() {
    connected = true;
  }

  @Override
  public void disconnect() {
    connected = false;
  }

  @Override
  public ConnectionTestResult testConnection() {
    try {
      RestRequest request = new RestRequest("GET", config.url(), config.headers(), null);
      RestResponse response = fetcher.fetch(request);
      if (response.statusCode() >= 200 && response.statusCode() < 300) {
        return ConnectionTestResult.ok(getType(), "REST " + response.statusCode());
      }
      return ConnectionTestResult.failure(
          getType(), "HTTP " + response.statusCode() + "：" + response.body());
    } catch (RuntimeException e) {
      return ConnectionTestResult.failure(getType(), e.getMessage());
    }
  }

  @Override
  public List<String> discoverSchemas() {
    requireConnected();
    return List.of("rest");
  }

  @Override
  public SchemaDescriptor getSchema(String schema) {
    requireConnected();
    return new SchemaDescriptor(schema, List.of());
  }

  @Override
  public List<Map<String, Object>> readData(ReadRequest request) {
    requireConnected();
    String url = pagedUrl(request);
    RestResponse response = fetcher.fetch(new RestRequest("GET", url, config.headers(), null));
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new ConnectorException(
          "REST 请求失败: HTTP " + response.statusCode() + " —— " + response.body());
    }
    return parseRows(response.body());
  }

  /** 拼出带分页参数的完整 URL。 */
  private String pagedUrl(ReadRequest request) {
    int page = config.pageSize() == 0 ? 1 : request.offset() / config.pageSize() + 1;
    String separator = config.url().contains("?") ? "&" : "?";
    return config.url()
        + separator + config.pageParam() + "=" + page
        + "&" + config.sizeParam() + "=" + Math.max(request.limit(), config.pageSize());
  }

  /**
   * 解析 JSON 数组响应。
   *
   * <p>这里只做「数组 → 行映射」的最小解析，不引第三方 JSON 库：
   * REST 响应的字段结构千差万别，真正的字段翻译属于 Data Mapping 的职责，
   * 连接器不应抢先做复杂解析。
   */
  private List<Map<String, Object>> parseRows(String body) {
    if (body == null || body.isBlank() || "[]".equals(body.trim())) {
      return List.of();
    }
    String text = body.trim();
    if (!text.startsWith("[") || !text.endsWith("]")) {
      throw new ConnectorException("REST 响应不是 JSON 数组，无法按行读取");
    }
    String content = text.substring(1, text.length() - 1).trim();
    if (content.isEmpty()) {
      return List.of();
    }
    // 单个对象的最简解析：提取顶层 "key": value 对。
    Map<String, Object> row = new LinkedHashMap<>();
    for (String part : splitTopLevel(content)) {
      int colon = part.indexOf(':');
      if (colon <= 0) {
        continue;
      }
      String key = part.substring(0, colon).trim().replace("\"", "");
      String value = part.substring(colon + 1).trim();
      row.put(key, unquote(value));
    }
    return List.of(row);
  }

  private List<String> splitTopLevel(String content) {
    List<String> parts = new java.util.ArrayList<>();
    int depth = 0;
    boolean inString = false;
    int start = 0;
    for (int i = 0; i < content.length(); i++) {
      char c = content.charAt(i);
      if (c == '"') {
        inString = !inString;
      } else if (!inString) {
        if (c == '{' || c == '[') {
          depth++;
        } else if (c == '}' || c == ']') {
          depth--;
        } else if (c == ',' && depth == 0) {
          parts.add(content.substring(start, i));
          start = i + 1;
        }
      }
    }
    parts.add(content.substring(start));
    return parts;
  }

  private Object unquote(String value) {
    if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
      return value.substring(1, value.length() - 1);
    }
    if ("true".equals(value)) {
      return Boolean.TRUE;
    }
    if ("false".equals(value)) {
      return Boolean.FALSE;
    }
    if ("null".equals(value)) {
      return null;
    }
    try {
      return new java.math.BigDecimal(value);
    } catch (NumberFormatException e) {
      return value;
    }
  }

  @Override
  public QueryResult executeQuery(String query, Map<String, Object> parameters) {
    requireConnected();
    List<Map<String, Object>> rows = readData(new ReadRequest(query, List.of(), 100, 0));
    List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.get(0).keySet());
    return new QueryResult(columns, rows);
  }

  @Override
  public ConnectorCapabilities getCapabilities() {
    return ConnectorCapabilities.readOnly();
  }

  @Override
  public HealthStatus getHealthStatus() {
    return connected ? HealthStatus.healthy() : HealthStatus.unavailable("未连接");
  }

  @Override
  public String getType() {
    return "rest";
  }

  private void requireConnected() {
    if (!connected) {
      throw new ConnectorException("REST 连接器尚未连接，请先调用 connect()");
    }
  }

  /** HTTP 请求执行器，便于替换实现。 */
  @FunctionalInterface
  public interface HttpFetcher {
    /** 发起一次请求。 */
    RestResponse fetch(RestRequest request);
  }
}
