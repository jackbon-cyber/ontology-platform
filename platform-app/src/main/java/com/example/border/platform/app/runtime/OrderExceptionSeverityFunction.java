package com.example.border.platform.app.runtime;

import java.math.BigDecimal;

/**
 * 订单异常等级判定函数。
 *
 * <p>金额精度敏感字段使用 {@link BigDecimal}，不使用 double/float；
 * 高风险阈值集中定义为常量，避免在规则里散落魔法值。
 */
public final class OrderExceptionSeverityFunction {

  /** 高风险金额阈值。 */
  public static final BigDecimal HIGH_RISK_AMOUNT = new BigDecimal("10000.00");

  /** 高风险逾期天数阈值。 */
  public static final int HIGH_RISK_OVERDUE_DAYS = 30;

  private OrderExceptionSeverityFunction() {
  }

  /**
   * 计算订单异常等级。
   *
   * @param amount 订单金额
   * @param overdueDays 逾期天数
   * @return LOW / MEDIUM / HIGH
   */
  public static String assess(BigDecimal amount, int overdueDays) {
    BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount;
    if (safeAmount.compareTo(HIGH_RISK_AMOUNT) >= 0
        || overdueDays >= HIGH_RISK_OVERDUE_DAYS) {
      return "HIGH";
    }
    return safeAmount.compareTo(BigDecimal.ZERO) > 0 ? "MEDIUM" : "LOW";
  }
}
