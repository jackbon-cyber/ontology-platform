package com.example.border.platform.logic.rule;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 受限规则执行引擎。
 *
 * <p>只解释 ExpressionParser 产出的节点树，不做反射、脚本编译或动态类加载；
 * 求值过程中把每个子表达式的结果写入 trace，便于审计「为什么命中」。
 */
public class RuleEngine {

  private final Map<String, RuleDefinition> rules = new LinkedHashMap<>();

  public RuleEngine(List<RuleDefinition> rules) {
    for (RuleDefinition rule : rules) {
      this.rules.put(rule.name(), rule);
    }
  }

  /**
   * 按名称求值。
   *
   * @param ruleName 规则名
   * @param facts 事实集合
   * @return 求值结果
   * @throws RuleDefinitionException 规则未定义
   */
  public RuleEvaluation evaluate(String ruleName, Map<String, Object> facts) {
    RuleDefinition rule = rules.get(ruleName);
    if (rule == null) {
      throw new RuleDefinitionException("规则不存在: " + ruleName);
    }
    Map<String, Object> trace = new LinkedHashMap<>();
    Object result = evaluateNode(rule.parsed(), facts, trace);
    boolean matched = Boolean.TRUE.equals(result);
    return RuleEvaluation.of(
        rule.name(), rule.version(), matched, matched ? rule.output() : null, trace);
  }

  private Object evaluateNode(
      ExpressionNode node, Map<String, Object> facts, Map<String, Object> trace) {
    if (node instanceof ExpressionNode.Literal literal) {
      return literal.value();
    }
    if (node instanceof ExpressionNode.Reference reference) {
      return facts.get(reference.name());
    }
    if (node instanceof ExpressionNode.Not not) {
      Object value = evaluateNode(not.operand(), facts, trace);
      return !truthy(value);
    }
    ExpressionNode.Binary binary = (ExpressionNode.Binary) node;
    // 短路求值：AND 左侧为假时不执行右侧，避免无谓计算也避免除零风险扩散。
    if (binary.operator().equals("AND") && !truthy(evaluateNode(binary.left(), facts, trace))) {
      trace.put(describe(binary), Boolean.FALSE);
      return Boolean.FALSE;
    }
    if (binary.operator().equals("OR") && truthy(evaluateNode(binary.left(), facts, trace))) {
      trace.put(describe(binary), Boolean.TRUE);
      return Boolean.TRUE;
    }
    Object left = evaluateNode(binary.left(), facts, trace);
    Object right = evaluateNode(binary.right(), facts, trace);
    Object value = apply(binary.operator(), left, right);
    trace.put(describe(binary), value);
    return value;
  }

  private Object apply(String operator, Object left, Object right) {
    if (left == null || right == null) {
      return Boolean.FALSE;
    }
    switch (operator) {
      case "=":
        return compare(left, right) == 0;
      case "!=":
        return compare(left, right) != 0;
      case ">":
        return compare(left, right) > 0;
      case "<":
        return compare(left, right) < 0;
      case ">=":
        return compare(left, right) >= 0;
      case "<=":
        return compare(left, right) <= 0;
      case "AND":
        return truthy(left) && truthy(right);
      case "OR":
        return truthy(left) || truthy(right);
      case "+":
      case "-":
      case "*":
      case "/":
        return arithmetic(operator, number(left), number(right));
      default:
        throw new RuleDefinitionException("不支持的运算符: " + operator);
    }
  }

  private int compare(Object left, Object right) {
    if (left instanceof Number || right instanceof Number) {
      return number(left).compareTo(number(right));
    }
    return String.valueOf(left).compareTo(String.valueOf(right));
  }

  private BigDecimal number(Object value) {
    if (value instanceof BigDecimal decimal) {
      return decimal;
    }
    if (value instanceof Number number) {
      return BigDecimal.valueOf(number.doubleValue());
    }
    try {
      return new BigDecimal(String.valueOf(value));
    } catch (NumberFormatException e) {
      throw new RuleDefinitionException("无法按数值比较: " + value, e);
    }
  }

  private BigDecimal arithmetic(String operator, BigDecimal left, BigDecimal right) {
    switch (operator) {
      case "+":
        return left.add(right);
      case "-":
        return left.subtract(right);
      case "*":
        return left.multiply(right);
      case "/":
        if (right.compareTo(BigDecimal.ZERO) == 0) {
          throw new RuleDefinitionException("除数不能为零");
        }
        return left.divide(right, 8, java.math.RoundingMode.HALF_UP);
      default:
        throw new RuleDefinitionException("不支持的算术运算: " + operator);
    }
  }

  private boolean truthy(Object value) {
    return Boolean.TRUE.equals(value);
  }

  private String describe(ExpressionNode.Binary binary) {
    return render(binary.left()) + " " + binary.operator() + " " + render(binary.right());
  }

  private String render(ExpressionNode node) {
    if (node instanceof ExpressionNode.Reference reference) {
      return reference.name();
    }
    if (node instanceof ExpressionNode.Literal literal) {
      return String.valueOf(literal.value());
    }
    if (node instanceof ExpressionNode.Not not) {
      return "NOT " + render(not.operand());
    }
    ExpressionNode.Binary binary = (ExpressionNode.Binary) node;
    return "(" + describe(binary) + ")";
  }
}
