package com.example.border.platform.action;

import java.util.Map;

/**
 * 动作请求。
 *
 * @param actionId 动作 id
 * @param idempotencyKey 幂等键
 * @param params 参数
 */
public record ActionRequest(String actionId, String idempotencyKey, Map<String, Object> params) {

  public ActionRequest {
    if (actionId == null || actionId.isBlank()) {
      throw new IllegalArgumentException("动作 id 不能为空");
    }
    params = params == null ? Map.of() : Map.copyOf(params);
  }
}
