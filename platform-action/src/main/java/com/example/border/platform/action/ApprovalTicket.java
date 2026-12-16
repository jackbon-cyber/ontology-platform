package com.example.border.platform.action;

/**
 * 审批单。
 *
 * @param id 审批单 id
 * @param actionId 动作 id
 * @param approver 审批人
 * @param approved 是否通过
 * @param reason 拒绝理由
 */
public record ApprovalTicket(
    String id, String actionId, String approver, boolean approved, String reason) {
}
