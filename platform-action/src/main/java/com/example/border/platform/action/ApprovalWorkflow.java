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

  /** 待审批单数量（不含已拒绝）。 */
  public int pendingCount() {
    return pendingTickets().size();
  }

  /** 待审批单详情：未批准且未拒绝（内存实现以拒绝理由非空判定已拒绝）。 */
  public List<ApprovalTicket> pendingTickets() {
    return tickets.values().stream()
        .filter(ticket -> !ticket.approved() && ticket.reason() == null)
        .toList();
  }

  /** 待审批单 id（测试用，语义与 pendingTickets 一致：不含已拒绝）。 */
  public List<String> pending() {
    return pendingTickets().stream().map(ApprovalTicket::id).toList();
  }

  /** 查询审批单详情；不存在抛异常，供编排层展示待审项。 */
  public ApprovalTicket ticket(String id) {
    return require(id);
  }

  private ApprovalTicket require(String id) {
    ApprovalTicket ticket = tickets.get(id);
    if (ticket == null) {
      throw new ActionException("审批单不存在: " + id);
    }
    return ticket;
  }
}
