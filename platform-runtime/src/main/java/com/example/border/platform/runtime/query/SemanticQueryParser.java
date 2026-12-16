package com.example.border.platform.runtime.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 语义查询 DSL 的解析器。
 *
 * <p>语法（中文关键字，面向业务与 Agent）：
 *
 * <pre>
 *   从 &lt;对象类型&gt; 查询 &lt;属性&gt;[, &lt;属性&gt;]...
 *     [当 &lt;属性&gt; &lt;运算符&gt; &lt;值&gt; [且 &lt;属性&gt; &lt;运算符&gt; &lt;值&gt;]...]
 *     [排序 &lt;属性&gt; [倒序]]
 *     [最多 &lt;n&gt; 条]
 * </pre>
 *
 * <p><b>为什么要自造一套而不是复用 SQL</b>：SQL 以库表为中心，而本平台的契约是
 * 「以业务对象表达查询」（规格明确要求）。让业务方写 SQL 等于把物理模型泄漏出去，
 * 也失去了在执行前按本体校验属性的机会。
 */
public final class SemanticQueryParser {

  private static final String KEYWORD_FROM = "从";
  private static final String KEYWORD_SELECT = "查询";
  private static final String KEYWORD_WHERE = "当";
  private static final String KEYWORD_AND = "且";
  private static final String KEYWORD_ORDER = "排序";
  private static final String KEYWORD_DESC = "倒序";
  private static final String KEYWORD_LIMIT = "最多";
  private static final String KEYWORD_LIMIT_SUFFIX = "条";

  private final List<QueryToken> tokens;
  private int position;

  private SemanticQueryParser(List<QueryToken> tokens) {
    this.tokens = tokens;
  }

  /**
   * 解析一条查询。
   *
   * @param input DSL 文本
   * @return AST
   * @throws QueryValidationException 语法错误
   */
  public static SemanticQuery parse(String input) {
    if (input == null || input.isBlank()) {
      throw new QueryValidationException("查询不能为空");
    }
    SemanticQueryParser parser = new SemanticQueryParser(QueryToken.lex(input.trim()));
    return parser.parseQuery();
  }

  private SemanticQuery parseQuery() {
    expectWord(KEYWORD_FROM, "查询必须以「从 <对象类型>」开头");
    String objectType = requireWord("缺少对象类型");

    expectWord(KEYWORD_SELECT, "缺少「查询」关键字");
    List<String> projections = new ArrayList<>();
    do {
      if (peekIsKeyword()) {
        break;
      }
      projections.add(requireWord("缺少属性名"));
    } while (matchComma());

    SemanticQuery.Filter filter = null;
    if (matchWord(KEYWORD_WHERE)) {
      filter = parseFilter();
    }

    String orderBy = null;
    boolean descending = false;
    if (matchWord(KEYWORD_ORDER)) {
      orderBy = requireWord("「排序」后缺少属性名");
      if (matchWord(KEYWORD_DESC)) {
        descending = true;
      }
    }

    int limit = 0;
    if (matchWord(KEYWORD_LIMIT)) {
      QueryToken number = next();
      if (number.kind() != QueryToken.Kind.NUMBER) {
        throw new QueryValidationException("「最多」后必须是数字");
      }
      limit = Integer.parseInt(number.text());
      if (!matchWord(KEYWORD_LIMIT_SUFFIX)) {
        throw new QueryValidationException("「最多 <n>」后缺少「条」");
      }
    }

    if (peek().kind() != QueryToken.Kind.EOF) {
      throw new QueryValidationException("无法解析的内容: " + peek().text());
    }
    return new SemanticQuery(objectType, projections, filter, orderBy, descending, limit);
  }

  private SemanticQuery.Filter parseFilter() {
    SemanticQuery.Filter left = parseComparison();
    while (matchWord(KEYWORD_AND)) {
      left = new SemanticQuery.And(left, parseComparison());
    }
    return left;
  }

  private SemanticQuery.Filter parseComparison() {
    String property = requireWord("过滤条件缺少属性名");
    QueryToken operator = next();
    if (operator.kind() != QueryToken.Kind.OPERATOR) {
      throw new QueryValidationException("属性 " + property + " 后缺少比较运算符");
    }
    QueryToken value = next();
    Object parsedValue = switch (value.kind()) {
      case STRING -> value.text();
      case NUMBER -> value.text().contains(".")
          ? new java.math.BigDecimal(value.text())
          : (Object) Integer.valueOf(value.text());
      case WORD -> value.text();
      default -> throw new QueryValidationException("比较值不合法: " + value.text());
    };
    return new SemanticQuery.Comparison(property, operator.text(), parsedValue);
  }

  /** 当前记号是否是后续子句的关键字，用于判断投影列表何时结束。 */
  private boolean peekIsKeyword() {
    if (peek().kind() != QueryToken.Kind.WORD) {
      return true;
    }
    String text = peek().text();
    return text.equals(KEYWORD_WHERE) || text.equals(KEYWORD_ORDER) || text.equals(KEYWORD_LIMIT);
  }

  private void expectWord(String expected, String message) {
    if (!matchWord(expected)) {
      throw new QueryValidationException(message);
    }
  }

  private boolean matchWord(String word) {
    if (peek().kind() == QueryToken.Kind.WORD && peek().text().equals(word)) {
      position++;
      return true;
    }
    return false;
  }

  private boolean matchComma() {
    if (peek().kind() == QueryToken.Kind.COMMA) {
      position++;
      return true;
    }
    return false;
  }

  private String requireWord(String message) {
    QueryToken token = next();
    if (token.kind() != QueryToken.Kind.WORD) {
      throw new QueryValidationException(message + "（实际读到: " + token.text() + "）");
    }
    return token.text();
  }

  private QueryToken peek() {
    return tokens.get(position);
  }

  private QueryToken next() {
    return tokens.get(position++);
  }
}
