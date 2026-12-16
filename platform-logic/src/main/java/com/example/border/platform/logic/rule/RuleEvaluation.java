package com.example.border.platform.logic.rule;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 规则求值结果。
 *
 * @param ruleName 规则名
 * @param definitionVersion 规则版本
 * @param matched 是否命中
 * @param output 命中输出
 * @param trace 中间值
 */
public record RuleEvaluation(
    String ruleName,
    String definitionVersion,
    boolean matched,
    Object output,
    Map<String, Object> trace) {

  public RuleEvaluation {
    trace = trace == null ? Map.of() : Map.copyOf(trace);
  }

  /** 构造结果。 */
  public static RuleEvaluation of(
      String ruleName, String version, boolean matched, Object output, Map<String, Object> trace) {
    return new RuleEvaluation(ruleName, version, matched, output, new LinkedHashMap<>(trace));
  }
}
