package com.example.border.platform.action.rest;

import java.util.Map;

/**
 * REST HTTP 客户端抽象。
 *
 * <p>便于测试与替换实现；生产默认实现只依赖 JDK HttpClient。
 */
@FunctionalInterface
public interface RestHttpClient {
  /** 发起请求。 */
  RestHttpResponse send(
      String url, String method, Map<String, String> headers, String body, int timeoutMillis);
}
