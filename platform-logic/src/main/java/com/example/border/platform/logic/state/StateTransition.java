package com.example.border.platform.logic.state;

import java.time.Instant;
import java.util.Map;

/**
 * 状态转换记录。
 *
 * @param objectType 对象类型
 * @param from 起点
 * @param to 终点
 * @param action 动作
 * @param timestamp 时间
 */
public record StateTransition(
    String objectType, String from, String to, String action, Instant timestamp) {

  /** 创建转换记录。 */
  public static StateTransition of(
      String objectType, String from, String to, String action) {
    return new StateTransition(objectType, from, to, action, Instant.now());
  }
}
