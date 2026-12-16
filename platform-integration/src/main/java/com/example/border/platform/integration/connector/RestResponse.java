package com.example.border.platform.integration.connector;

/**
 * REST 响应。
 *
 * @param statusCode  HTTP 状态码
 * @param body        响应体
 */
public record RestResponse(int statusCode, String body) {
}
