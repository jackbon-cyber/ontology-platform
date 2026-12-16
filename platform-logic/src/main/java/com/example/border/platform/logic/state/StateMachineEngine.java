package com.example.border.platform.logic.state;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 状态机引擎：执行前校验动作、起止状态与业务条件。
 *
 * <p>拒绝时给出当前状态的全部合法目标，避免调用方靠猜。
 */
public class StateMachineEngine {

  private final Map<String, StateMachineDefinition> machines = new LinkedHashMap<>();

  public StateMachineEngine(List<StateMachineDefinition> definitions) {
    for (StateMachineDefinition definition : definitions) {
      machines.put(definition.objectType(), definition);
    }
  }

  /**
   * 执行状态转换。
   *
   * @param objectType 对象类型
   * @param from 当前状态
   * @param to 目标状态
   * @param action 动作
   * @param facts 业务事实
   * @return 转换记录
   * @throws StateMachineException 转换非法或条件不满足
   */
  public StateTransition transition(
      String objectType, String from, String to, String action, Map<String, Object> facts) {
    StateMachineDefinition machine = require(objectType);
    TransitionDefinition definition = machine.findAction(action)
        .orElseThrow(() -> new StateMachineException(
            "对象 " + objectType + " 不存在动作: " + action));
    if (!definition.from().equals(from)) {
      throw new StateMachineException(
          "动作 " + action + " 只能从 " + definition.from() + " 触发，当前为 " + from);
    }
    if (!definition.to().equals(to)) {
      throw new StateMachineException(
          "动作 " + action + " 只能到达 " + definition.to() + "，请求目标为 " + to
              + "；合法目标: " + machine.legalTargets(from));
    }
    for (String condition : definition.requiredConditions()) {
      if (!Boolean.TRUE.equals(facts.get(condition))) {
        throw new StateMachineException("转换条件不满足: " + condition);
      }
    }
    return StateTransition.of(objectType, from, to, action);
  }

  /**
   * 当前状态的合法目标。
   *
   * @param objectType 对象类型
   * @param from 当前状态
   * @return 合法目标集合
   */
  public Set<String> legalTargets(String objectType, String from) {
    return require(objectType).legalTargets(from);
  }

  private StateMachineDefinition require(String objectType) {
    StateMachineDefinition machine = machines.get(objectType);
    if (machine == null) {
      throw new StateMachineException("对象类型未定义状态机: " + objectType);
    }
    return machine;
  }
}
