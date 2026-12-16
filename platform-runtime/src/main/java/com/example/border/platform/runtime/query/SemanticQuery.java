package com.example.border.platform.runtime.query;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 语义查询的 AST。
 *
 * <p>AST 直接携带求值能力（{@link Filter#test}），而不是让执行器再写一遍
 * 「按类型分派」的 switch：过滤逻辑只有一份，加新算子时改一处。
 *
 * @param objectType  对象类型名
 * @param projections 要返回的属性；为空表示全部
 * @param filter      过滤条件；可为 null
 * @param orderBy     排序字段；可为 null
 * @param descending  是否倒序
 * @param limit       行数上限；0 表示不限
 */
public record SemanticQuery(
    String objectType,
    List<String> projections,
    Filter filter,
    String orderBy,
    boolean descending,
    int limit) {

  public SemanticQuery {
    projections = projections == null ? List.of() : List.copyOf(projections);
  }

  /** 过滤表达式。 */
  public sealed interface Filter permits Comparison, And {

    /** 求值所需引用的属性名，用于执行前的属性校验。 */
    List<String> referencedProperties();

    /**
     * 对一行数据求值。
     *
     * @param row 属性名 → 值
     * @return 是否满足
     */
    boolean test(Map<String, Object> row);
  }

  /**
   * 单个比较。
   *
   * @param property 属性名
   * @param operator 运算符
   * @param value    比较值
   */
  public record Comparison(String property, String operator, Object value) implements Filter {

    @Override
    public List<String> referencedProperties() {
      return List.of(property);
    }

    @Override
    public boolean test(Map<String, Object> row) {
      Object actual = row.get(property);
      if (actual == null) {
        // 属性缺失（例如新增可选属性后的旧实例）不参与比较，按「不满足」处理。
        return false;
      }
      int compared = compare(actual, value);
      return switch (operator) {
        case "=" -> compared == 0;
        case "!=", "<>" -> compared != 0;
        case ">" -> compared > 0;
        case ">=" -> compared >= 0;
        case "<" -> compared < 0;
        case "<=" -> compared <= 0;
        default -> throw new QueryValidationException("不支持的运算符: " + operator);
      };
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compare(Object left, Object right) {
      if (left instanceof Number l && right instanceof Number r) {
        return Double.compare(l.doubleValue(), r.doubleValue());
      }
      if (left instanceof Comparable comparable && right != null
          && left.getClass().isAssignableFrom(right.getClass())) {
        return comparable.compareTo(right);
      }
      return String.valueOf(left).compareTo(String.valueOf(right));
    }
  }

  /**
   * 逻辑与。
   *
   * @param left  左
   * @param right 右
   */
  public record And(Filter left, Filter right) implements Filter {

    @Override
    public List<String> referencedProperties() {
      List<String> merged = new ArrayList<>(left.referencedProperties());
      merged.addAll(right.referencedProperties());
      return merged;
    }

    @Override
    public boolean test(Map<String, Object> row) {
      return left.test(row) && right.test(row);
    }
  }
}
