package com.example.border.platform.logic.rule;

import java.util.Set;

/** 规则定义与解析工具。 */
public final class RuleDefinitions {

  private RuleDefinitions() {}

  /**
   * 解析规则并校验属性白名单。
   *
   * @param name 规则名
   * @param version 版本
   * @param expression 表达式
   * @param output 命中输出
   * @return 规则定义
   */
  public static RuleDefinition parse(String name, String version, String expression, String output) {
    return parse(name, version, expression, output, Set.of());
  }

  /**
   * 解析规则并校验属性白名单。
   *
   * @param allowedProperties 允许引用的属性；非空时引用白名单外属性会失败
   */
  public static RuleDefinition parse(
      String name, String version, String expression, String output,
      Set<String> allowedProperties) {
    RuleDefinition definition = new RuleDefinition(
        name, version, expression, output, allowedProperties);
    ExpressionNode parsed = definition.parsed();
    for (String property : ExpressionParser.references(parsed)) {
      if (!allowedProperties.isEmpty() && !allowedProperties.contains(property)) {
        throw new RuleDefinitionException("规则引用了不存在的属性: " + property);
      }
    }
    return definition;
  }
}
