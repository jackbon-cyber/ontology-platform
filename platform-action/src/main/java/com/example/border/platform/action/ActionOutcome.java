package com.example.border.platform.action;

/**
 * 动作最终结果。
 *
 * @param status 状态
 * @param result 执行结果
 * @param approvalId 审批单 id
 */
public record ActionOutcome(ActionStatus status, Object result, String approvalId) {

  /** 构造不带审批单的结果。 */
  public static ActionOutcome of(ActionStatus status, Object result) {
    return new ActionOutcome(status, result, null);
  }

  /** 构造等待审批结果。 */
  public static ActionOutcome pending(String approvalId) {
    return new ActionOutcome(ActionStatus.PENDING_APPROVAL, null, approvalId);
  }
}
