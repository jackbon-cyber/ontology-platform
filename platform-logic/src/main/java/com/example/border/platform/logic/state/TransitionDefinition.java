package com.example.border.platform.logic.state;

import java.util.List;
import java.util.Set;

/**
 * 转换定义。
 *
 * @param action 动作名
 * @param from 起点状态
 * @param to 终点状态
 * @param requiredConditions 必须全部为真的事实 key
 */
public record TransitionDefinition(
    String action, String from, String to, Set<String> requiredConditions) {

  public TransitionDefinition {
    requiredConditions = requiredConditions == null ? Set.of() : Set.copyOf(requiredConditions);
  }
}
