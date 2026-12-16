package com.example.border.platform.action;

import java.math.BigDecimal;

/**
 * 风险评估器。
 *
 * <p>金额阈值是常量而非魔法值：调整风险策略只需要改一处。
 */
public class RiskAssessor {

  /** 高风险金额阈值。 */
  public static final BigDecimal HIGH_RISK_THRESHOLD = new BigDecimal("10000");

  /**
   * 评估风险。
   *
   * @param request 动作请求
   * @return 风险等级
   */
  public RiskLevel assess(ActionRequest request) {
    if ("high_risk".equals(request.actionId())) {
      return RiskLevel.HIGH;
    }
    Object amount = request.params().get("amount");
    if (amount instanceof BigDecimal decimal && decimal.compareTo(HIGH_RISK_THRESHOLD) >= 0) {
      return RiskLevel.HIGH;
    }
    return RiskLevel.LOW;
  }
}
