package com.example.border.platform.integration.connector;

import java.util.Map;

/**
 * REST 请求描述。
 *
 * @param method  请求方法
 * @param url     完整 URL（含查询串）
 * @param headers 请求头
 * @param body    请求体；GET 时为 null
 */
public record RestRequest(String method, String url, Map<String, String> headers, String body) {

  public RestRequest {
    headers = headers == null ? java.util.Map.of() : java.util.Map.copyOf(headers);
  }
}
