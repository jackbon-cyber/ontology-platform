package com.example.border.platform.action;

import java.util.LinkedHashMap;
import java.util.Map;

/** 幂等键认领门。 */
public class IdempotencyGate {

  private final Map<String, ActionRequest> claimed = new LinkedHashMap<>();

  /**
   * 认领幂等键。
   *
   * @param request 请求
   * @return true 表示首次认领，false 表示重复提交
   * @throws ActionException 同键不同请求体
   */
  public boolean claim(ActionRequest request) {
    String key = request.idempotencyKey();
    ActionRequest previous = claimed.get(key);
    if (previous == null) {
      claimed.put(key, request);
      return true;
    }
    if (!previous.params().equals(request.params())
        || !previous.actionId().equals(request.actionId())) {
      throw new ActionException("幂等键 " + key + " 已用于不同的请求体");
    }
    return false;
  }
}
