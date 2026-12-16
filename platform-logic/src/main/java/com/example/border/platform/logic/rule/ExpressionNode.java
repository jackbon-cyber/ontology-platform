package com.example.border.platform.logic.rule;

/** 表达式节点。 */
public sealed interface ExpressionNode {

  /** 字面量。 */
  record Literal(Object value) implements ExpressionNode {}

  /** 属性引用。 */
  record Reference(String name) implements ExpressionNode {}

  /** 一元非。 */
  record Not(ExpressionNode operand) implements ExpressionNode {}

  /** 二元运算。 */
  record Binary(String operator, ExpressionNode left, ExpressionNode right)
      implements ExpressionNode {}
}
