package com.example.border.platform.action;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 内存审批工作流。
 *
 * <p>审批通过前外部系统绝不被调用；拒绝后无任何副作用，只记审批人与理由。
 */
public class ApprovalWorkflow {

  private final Map<String, ApprovalTicket> tickets = new LinkedHashMap<>();

  /** 创建审批单。 */
  public String create(String actionId) {
    String id = "approval-" + UUID.randomUUID();
    tickets.put(id, new ApprovalTicket(id, actionId, null, false, null));
    return id;
  }

  /** 审批通过。 */
  public void approve(String id, String approver) {
    ApprovalTicket current = require(id);
    tickets.put(id, new ApprovalTicket(
        current.id(), current.actionId(), approver, true, current.reason()));
  }

  /** 审批拒绝。 */
  public void reject(String id, String approver, String reason) {
    ApprovalTicket current = require(id);
    tickets.put(id, new ApprovalTicket(current.id(), current.actionId(), approver, false, reason));
  }

  /** 是否已通过。 */
  public boolean isApproved(String id) {
    return require(id).approved();
  }

  /** 待审批单数量。 */
  public int pendingCount() {
    return (int) tickets.values().stream().filter(ticket -> !ticket.approved()).count();
  }

  /** 测试用：待审批单 id。 */
  public List<String> pending() {
    return tickets.values().stream()
        .filter(ticket -> !ticket.approved())
        .map(ApprovalTicket::id)
        .toList();
  }

  private ApprovalTicket require(String id) {
    ApprovalTicket ticket = tickets.get(id);
    if (ticket == null) {
      throw new ActionException("审批单不存在: " + id);
    }
    return ticket;
  }
}
