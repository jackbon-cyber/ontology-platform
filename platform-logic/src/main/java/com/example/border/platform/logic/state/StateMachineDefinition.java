package com.example.border.platform.logic.state;

import java.util.List;
import java.util.Set;

/**
 * 状态机定义。
 *
 * @param objectType 对象类型
 * @param initialState 初始状态
 * @param transitions 转换集合
 */
public record StateMachineDefinition(
    String objectType, String initialState, List<TransitionDefinition> transitions) {

  public StateMachineDefinition {
    transitions = transitions == null ? List.of() : List.copyOf(transitions);
  }

  /** 当前状态的合法目标状态。 */
  public Set<String> legalTargets(String from) {
    return transitions.stream()
        .filter(transition -> transition.from().equals(from))
        .map(TransitionDefinition::to)
        .collect(java.util.stream.Collectors.toCollection(java.util.LinkedHashSet::new));
  }

  /** 查找动作定义。 */
  public java.util.Optional<TransitionDefinition> findAction(String action) {
    return transitions.stream()
        .filter(transition -> transition.action().equals(action))
        .findFirst();
  }
}
