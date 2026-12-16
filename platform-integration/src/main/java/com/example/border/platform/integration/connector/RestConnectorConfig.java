package com.example.border.platform.integration.connector;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * REST 连接器配置。
 *
 * <p>分页、鉴权、超时全部显式配置：
 * REST 端点千差万别，写死默认值会让接入新系统时「看起来连通、
 * 实际只拿到第一页」这类问题很难被发现。
 *
 * @param baseUrl       服务根地址
 * @param path          资源路径
 * @param pageParam     页码参数名
 * @param sizeParam     每页条数参数名
 * @param pageSize      每页条数
 * @param authHeader    鉴权头名
 * @param authValue     鉴权头值
 * @param timeoutMillis 超时（毫秒）
 */
public record RestConnectorConfig(
    String baseUrl,
    String path,
    String pageParam,
    String sizeParam,
    int pageSize,
    String authHeader,
    String authValue,
    int timeoutMillis) {

  /** 默认页码参数。 */
  public static final String DEFAULT_PAGE_PARAM = "page";
  /** 默认每页条数参数。 */
  public static final String DEFAULT_SIZE_PARAM = "size";
  /** 默认每页条数。 */
  public static final int DEFAULT_PAGE_SIZE = 100;
  /** 默认超时。 */
  public static final int DEFAULT_TIMEOUT_MILLIS = 5000;

  public RestConnectorConfig {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalArgumentException("baseUrl 不能为空");
    }
    if (path == null || path.isBlank()) {
      throw new IllegalArgumentException("path 不能为空");
    }
    if (pageSize <= 0) {
      throw new IllegalArgumentException("pageSize 必须为正数");
    }
    if (timeoutMillis <= 0) {
      throw new IllegalArgumentException("超时必须为正数");
    }
  }

  /** 创建默认配置。 */
  public static RestConnectorConfig of(String baseUrl, String path) {
    return new RestConnectorConfig(
        baseUrl, path, DEFAULT_PAGE_PARAM, DEFAULT_SIZE_PARAM,
        DEFAULT_PAGE_SIZE, null, null, DEFAULT_TIMEOUT_MILLIS);
  }

  /** 设置页码参数名。 */
  public RestConnectorConfig withPageParam(String pageParam) {
    return copy(pageParam, sizeParam, pageSize, authHeader, authValue, timeoutMillis);
  }

  /** 设置每页条数参数名。 */
  public RestConnectorConfig withSizeParam(String sizeParam) {
    return copy(pageParam, sizeParam, pageSize, authHeader, authValue, timeoutMillis);
  }

  /** 设置每页条数。 */
  public RestConnectorConfig withPageSize(int pageSize) {
    return copy(pageParam, sizeParam, pageSize, authHeader, authValue, timeoutMillis);
  }

  /** 设置 Bearer Token 鉴权。 */
  public RestConnectorConfig withBearerToken(String token) {
    return copy(pageParam, sizeParam, pageSize, "Authorization", "Bearer " + token, timeoutMillis);
  }

  /** 设置超时。 */
  public RestConnectorConfig withTimeoutMillis(int timeoutMillis) {
    return copy(pageParam, sizeParam, pageSize, authHeader, authValue, timeoutMillis);
  }

  /** 完整 URL（去掉重复斜杠）。 */
  public String url() {
    String left = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    String right = path.startsWith("/") ? path : "/" + path;
    return left + right;
  }

  /** 鉴权请求头；未配置鉴权时返回空映射。 */
  public Map<String, String> headers() {
    Map<String, String> headers = new LinkedHashMap<>();
    if (authHeader != null && authValue != null) {
      headers.put(authHeader, authValue);
    }
    return headers;
  }

  private RestConnectorConfig copy(
      String pageParam, String sizeParam, int pageSize,
      String authHeader, String authValue, int timeoutMillis) {
    return new RestConnectorConfig(
        baseUrl, path, pageParam, sizeParam, pageSize, authHeader, authValue, timeoutMillis);
  }
}
