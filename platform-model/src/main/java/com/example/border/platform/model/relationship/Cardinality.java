package com.example.border.platform.model.relationship;

/**
 * 关系类型的基数。
 *
 * <p>基数决定图查询与实例校验的语义：一对多时源对象可指向多个目标，
 * 多对一则相反。放在枚举里而不是散落的字符串比较，避免拼写错误导致静默放行。
 */
public enum Cardinality {

  /** 一对一。 */
  ONE_TO_ONE,

  /** 一对多：源对象指向多个目标对象。 */
  ONE_TO_MANY,

  /** 多对一：多个源对象指向同一目标对象。 */
  MANY_TO_ONE,

  /** 多对多。 */
  MANY_TO_MANY;

  /**
   * 解析基数名称。
   *
   * @param value 名称，忽略大小写
   * @return 基数
   * @throws IllegalArgumentException 名称无法识别
   */
  public static Cardinality parse(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("基数不能为空");
    }
    try {
      return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException exception) {
      throw new IllegalArgumentException("无法识别的基数: " + value);
    }
  }
}
