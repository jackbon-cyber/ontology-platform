package com.example.border.platform.action;

/** 动作状态。 */
public enum ActionStatus {
  /** 等待审批。 */
  PENDING_APPROVAL,
  /** 执行并验证成功。 */
  SUCCEEDED,
  /** 执行成功但结果验证失败。 */
  VERIFICATION_FAILED,
  /** 审批拒绝。 */
  REJECTED
}
