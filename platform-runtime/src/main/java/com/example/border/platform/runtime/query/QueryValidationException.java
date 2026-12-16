package com.example.border.platform.runtime.query;

/**
 * 查询非法：语法错误、未知对象类型或未知属性。
 *
 * <p>统一一个异常类型，让调用方（REST 层、Agent）能用同一套映射
 * 转成 400 而不是 500。
 */
public class QueryValidationException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public QueryValidationException(String message) {
    super(message);
  }
}
