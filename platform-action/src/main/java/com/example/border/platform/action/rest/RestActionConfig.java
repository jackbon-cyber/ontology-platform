package com.example.border.platform.action.rest;

/**
 * REST Action 配置。
 *
 * @param url 目标 URL
 * @param method HTTP 方法
 * @param authHeader 鉴权头名
 * @param authValue 鉴权头值
 * @param timeoutMillis 超时
 * @param maxAttempts 最大尝试次数
 */
public record RestActionConfig(
    String url, String method, String authHeader, String authValue,
    int timeoutMillis, int maxAttempts) {

  public RestActionConfig {
    if (url == null || url.isBlank()) {
      throw new IllegalArgumentException("URL 不能为空");
    }
    if (method == null || method.isBlank()) {
      throw new IllegalArgumentException("HTTP 方法不能为空");
    }
    if (timeoutMillis <= 0) {
      throw new IllegalArgumentException("超时必须为正数");
    }
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("最大尝试次数必须为正数");
    }
  }
}
