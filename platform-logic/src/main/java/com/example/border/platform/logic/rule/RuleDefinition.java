package com.example.border.platform.logic.rule;

import java.util.List;
import java.util.Set;

/**
 * 规则定义。
 *
 * @param name      规则名
 * @param version   版本
 * @param expression 受限表达式
 * @param output    命中时输出
 * @param allowedProperties 允许引用的属性；为空表示不做属性白名单校验
 */
public record RuleDefinition(
    String name,
    String version,
    String expression,
    String output,
    Set<String> allowedProperties) {

  public RuleDefinition {
    if (name == null || name.isBlank()) {
      throw new RuleDefinitionException("规则名不能为空");
    }
    if (version == null || version.isBlank()) {
      throw new RuleDefinitionException("规则版本不能为空");
    }
    allowedProperties = allowedProperties == null ? Set.of() : Set.copyOf(allowedProperties);
  }

  /** 解析表达式的节点树。 */
  public ExpressionNode parsed() {
    return ExpressionParser.parse(expression);
  }

  /** 引用的属性列表（按出现顺序）。 */
  public List<String> properties() {
    return ExpressionParser.references(parsed());
  }
}
