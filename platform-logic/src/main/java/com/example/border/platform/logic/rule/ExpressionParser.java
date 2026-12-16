package com.example.border.platform.logic.rule;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 受限表达式解析器：只接受属性、字面量、比较、AND/OR/NOT、加减乘除与括号。
 *
 * <p>不解析方法调用、下标、赋值、反引号等任何脚本语法；
 * 这是「不允许执行任意脚本」要求的第一道闸。
 */
public final class ExpressionParser {

  private static final Set<String> ALLOWED_OPERATORS = Set.of(
      "OR", "AND", "=", "!=", "<", ">", "<=", ">=", "+", "-", "*", "/");

  private ExpressionParser() {}

  /** 解析表达式。 */
  public static ExpressionNode parse(String expression) {
    if (expression == null || expression.isBlank()) {
      throw new RuleDefinitionException("表达式不能为空");
    }
    Parser parser = new Parser(Tokenizer.tokenize(expression));
    ExpressionNode node = parser.parseOr();
    if (!parser.atEnd()) {
      throw new RuleDefinitionException("无法解析的表达式片段: " + parser.peek());
    }
    return node;
  }

  /** 收集表达式引用的属性，按出现顺序去重。 */
  public static List<String> references(ExpressionNode node) {
    Set<String> names = new LinkedHashSet<>();
    collect(node, names);
    return List.copyOf(names);
  }

  private static void collect(ExpressionNode node, Set<String> names) {
    if (node instanceof ExpressionNode.Reference reference) {
      names.add(reference.name());
    } else if (node instanceof ExpressionNode.Not not) {
      collect(not.operand(), names);
    } else if (node instanceof ExpressionNode.Binary binary) {
      collect(binary.left(), names);
      collect(binary.right(), names);
    }
  }

  /** 词法分析。 */
  private static final class Tokenizer {
    private static final Set<String> FORBIDDEN = Set.of(
        "Runtime", "System", "exec", "new", "class", "import", "return", "(");

    private static List<String> tokenize(String text) {
      List<String> tokens = new ArrayList<>();
      int i = 0;
      while (i < text.length()) {
        char c = text.charAt(i);
        if (Character.isWhitespace(c)) {
          i++;
        } else if (c == '\'' || c == '"') {
          int end = text.indexOf(c, i + 1);
          if (end < 0) {
            throw new RuleDefinitionException("字符串字面量未闭合");
          }
          tokens.add(text.substring(i, end + 1));
          i = end + 1;
        } else if (c == '(' || c == ')') {
          tokens.add(String.valueOf(c));
          i++;
        } else if (isOperatorChar(c)) {
          int end = i + 1;
          if (end < text.length() && isOperatorChar(text.charAt(end))) {
            end++;
          }
          tokens.add(text.substring(i, end));
          i = end;
        } else if (Character.isJavaIdentifierStart(c)) {
          int end = i + 1;
          while (end < text.length() && Character.isJavaIdentifierPart(text.charAt(end))) {
            end++;
          }
          String word = text.substring(i, end);
          String upper = word.toUpperCase(java.util.Locale.ROOT);
          if (ALLOWED_OPERATORS.contains(upper) && !upper.equals(word)) {
            tokens.add(upper);
          } else {
            if (FORBIDDEN.contains(word) && !ALLOWED_OPERATORS.contains(upper)) {
              throw new RuleDefinitionException("表达式包含不允许的脚本片段: " + word);
            }
            tokens.add(word);
          }
          i = end;
        } else if (Character.isDigit(c)) {
          int end = i + 1;
          while (end < text.length() && (Character.isDigit(text.charAt(end))
              || text.charAt(end) == '.')) {
            end++;
          }
          tokens.add(text.substring(i, end));
          i = end;
        } else {
          throw new RuleDefinitionException("表达式包含非法字符: " + c);
        }
      }
      validateTokens(tokens);
      return tokens;
    }

    private static boolean isOperatorChar(char c) {
      return "=!<>+-*/".indexOf(c) >= 0;
    }

    private static void validateTokens(List<String> tokens) {
      for (String token : tokens) {
        if (token.contains(".") && !isNumber(token)) {
          throw new RuleDefinitionException("不允许方法调用或属性链: " + token);
        }
      }
    }

    private static boolean isNumber(String token) {
      try {
        new java.math.BigDecimal(token);
        return true;
      } catch (NumberFormatException e) {
        return false;
      }
    }
  }

  /** 递归下降解析器。 */
  private static final class Parser {
    private final List<String> tokens;
    private int position;

    private Parser(List<String> tokens) {
      this.tokens = tokens;
    }

    private boolean atEnd() {
      return position >= tokens.size();
    }

    private String peek() {
      return atEnd() ? "" : tokens.get(position);
    }

    private boolean consume(String token) {
      if (!atEnd() && peek().equals(token)) {
        position++;
        return true;
      }
      return false;
    }

    private ExpressionNode parseOr() {
      ExpressionNode left = parseAnd();
      while (consume("OR")) {
        left = new ExpressionNode.Binary("OR", left, parseAnd());
      }
      return left;
    }

    private ExpressionNode parseAnd() {
      ExpressionNode left = parseComparison();
      while (consume("AND")) {
        left = new ExpressionNode.Binary("AND", left, parseComparison());
      }
      return left;
    }

    private ExpressionNode parseComparison() {
      ExpressionNode left = parseAdditive();
      while (!atEnd() && isComparison(peek())) {
        String operator = peek();
        position++;
        left = new ExpressionNode.Binary(operator, left, parseAdditive());
      }
      return left;
    }

    private ExpressionNode parseAdditive() {
      ExpressionNode left = parseMultiplicative();
      while (!atEnd() && (peek().equals("+") || peek().equals("-"))) {
        String operator = peek();
        position++;
        left = new ExpressionNode.Binary(operator, left, parseMultiplicative());
      }
      return left;
    }

    private ExpressionNode parseMultiplicative() {
      ExpressionNode left = parseUnary();
      while (!atEnd() && (peek().equals("*") || peek().equals("/"))) {
        String operator = peek();
        position++;
        left = new ExpressionNode.Binary(operator, left, parseUnary());
      }
      return left;
    }

    private ExpressionNode parseUnary() {
      if (consume("NOT") || consume("!")) {
        return new ExpressionNode.Not(parseUnary());
      }
      if (consume("(")) {
        ExpressionNode node = parseOr();
        if (!consume(")")) {
          throw new RuleDefinitionException("括号未闭合");
        }
        return node;
      }
      if (atEnd()) {
        throw new RuleDefinitionException("表达式意外结束");
      }
      String token = peek();
      position++;
      if (isQuoted(token)) {
        return new ExpressionNode.Literal(unquote(token));
      }
      if (isNumberToken(token)) {
        return new ExpressionNode.Literal(new java.math.BigDecimal(token));
      }
      if (ALLOWED_OPERATORS.contains(token.toUpperCase(java.util.Locale.ROOT))) {
        throw new RuleDefinitionException("运算符位置错误: " + token);
      }
      return new ExpressionNode.Reference(token);
    }

    private static boolean isComparison(String token) {
      return Set.of("=", "!=", "<", ">", "<=", ">=").contains(token);
    }

    private static boolean isQuoted(String token) {
      return token.length() >= 2
          && ((token.startsWith("'") && token.endsWith("'"))
          || (token.startsWith("\"") && token.endsWith("\"")));
    }

    private static String unquote(String token) {
      return token.substring(1, token.length() - 1);
    }

    private static boolean isNumberToken(String token) {
      try {
        new java.math.BigDecimal(token);
        return true;
      } catch (NumberFormatException e) {
        return false;
      }
    }
  }
}
