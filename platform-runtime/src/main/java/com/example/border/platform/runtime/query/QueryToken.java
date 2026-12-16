package com.example.border.platform.runtime.query;

import java.util.ArrayList;
import java.util.List;

/**
 * 语义查询的词法单元。
 *
 * <p>DSL 用中文关键字，因为它的读者是业务人员与 Agent，而不是程序员。
 * 词法分析放在解析之前，避免解析器里塞满字符串判断。
 */
final class QueryToken {

  /** 记号种类。 */
  enum Kind {
    /** 关键字或标识符。 */
    WORD,
    /** 字符串字面量。 */
    STRING,
    /** 数字字面量。 */
    NUMBER,
    /** 比较运算符。 */
    OPERATOR,
    /** 逗号。 */
    COMMA,
    /** 结束。 */
    EOF
  }

  private final Kind kind;
  private final String text;

  private QueryToken(Kind kind, String text) {
    this.kind = kind;
    this.text = text;
  }

  Kind kind() {
    return kind;
  }

  String text() {
    return text;
  }

  /** 拆词。 */
  static List<QueryToken> lex(String input) {
    List<QueryToken> tokens = new ArrayList<>();
    int index = 0;
    while (index < input.length()) {
      char c = input.charAt(index);
      if (Character.isWhitespace(c)) {
        index++;
      } else if (c == ',') {
        tokens.add(new QueryToken(Kind.COMMA, ","));
        index++;
      } else if (c == '\'' || c == '"') {
        int end = input.indexOf(c, index + 1);
        if (end < 0) {
          throw new QueryValidationException("字符串未闭合: " + input.substring(index));
        }
        tokens.add(new QueryToken(Kind.STRING, input.substring(index + 1, end)));
        index = end + 1;
      } else if (c == '=' || c == '!' || c == '<' || c == '>') {
        // 两字符运算符优先，如 >=、!=、<=。
        String two = index + 1 < input.length() ? input.substring(index, index + 2) : "";
        if (List.of(">=", "<=", "!=", "<>").contains(two)) {
          tokens.add(new QueryToken(Kind.OPERATOR, two));
          index += 2;
        } else {
          tokens.add(new QueryToken(Kind.OPERATOR, String.valueOf(c)));
          index++;
        }
      } else if (Character.isDigit(c) || (c == '-' && index + 1 < input.length()
          && Character.isDigit(input.charAt(index + 1)))) {
        int start = index;
        index++;
        while (index < input.length()
            && (Character.isDigit(input.charAt(index)) || input.charAt(index) == '.')) {
          index++;
        }
        tokens.add(new QueryToken(Kind.NUMBER, input.substring(start, index)));
      } else {
        int start = index;
        while (index < input.length()
            && !Character.isWhitespace(input.charAt(index))
            && ",='\"!<>".indexOf(input.charAt(index)) < 0) {
          index++;
        }
        tokens.add(new QueryToken(Kind.WORD, input.substring(start, index)));
      }
    }
    tokens.add(new QueryToken(Kind.EOF, ""));
    return tokens;
  }
}
