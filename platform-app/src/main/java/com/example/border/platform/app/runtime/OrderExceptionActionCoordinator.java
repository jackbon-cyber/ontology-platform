package com.example.border.platform.app.runtime;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import com.example.border.platform.action.Precondition;
import com.example.border.platform.action.ResultVerifier;
import java.util.Map;
import java.util.Objects;

/**
 * 订单异常生产动作执行编排器。
 *
 * <p>把幂等门、前置条件、风险、审批、真实执行与回读验证接入生产链，
 * 消除既有 {@code ActionEngine} 默认 {@code result -> true} 的空验证。
 */
public final class OrderExceptionActionCoordinator {

  /** 动作标识常量。 */
  public static final String ACTION_RESOLVE_ORDER_EXCEPTION = "resolveOrderException";

  /** 验证失败状态常量。 */
  private static final String STATUS_VERIFICATION_FAILED = "VERIFICATION_FAILED";

  /** 成功状态常量。 */
  private static final String STATUS_SUCCEEDED = "SUCCEEDED";

  private final ProductionOntologyStore store;
  private final com.example.border.platform.app.security.PersistentIdempotencyGate idempotencyGate;
  private final com.example.border.platform.action.ActionEngine engine;

  /**
   * 构造生产动作编排器。
   *
   * @param store 真实实例仓储
   * @param tenant 租户
   * @param workspace 工作空间
   * @param approvals 审批工作流
   * @param audit 动作审计
   */
  public OrderExceptionActionCoordinator(
      ProductionOntologyStore store, String tenant, String workspace,
      com.example.border.platform.action.ApprovalWorkflow approvals,
      com.example.border.platform.action.InMemoryActionAudit audit) {
    this.store = store;
    this.idempotencyGate =
        new com.example.border.platform.app.security.PersistentIdempotencyGate(store, tenant);
    OrderExceptionActionExecutor executor = new OrderExceptionActionExecutor(store, tenant, workspace);
    ResultVerifier verifier = new OrderExceptionResultVerifier(store, tenant, workspace);
    this.engine = new com.example.border.platform.action.ActionEngine(
        executor, new com.example.border.platform.action.RiskAssessor(), approvals, verifier, audit);
  }

  /**
   * 执行受控订单异常动作。
   *
   * @param request 动作请求
   * @return 执行结果；重复幂等键返回首次成功结果
   */
  public com.example.border.platform.action.ActionOutcome execute(ActionRequest request) {
    if (!ACTION_RESOLVE_ORDER_EXCEPTION.equals(request.actionId())) {
      throw new com.example.border.platform.action.ActionException(
          "不支持的订单异常动作: " + request.actionId());
    }
    if (!idempotencyGate.claim(request)) {
      return replayOutcome(request);
    }
    try {
      com.example.border.platform.action.ActionOutcome outcome = engine.execute(
          request, Map.of("trace_id", request.idempotencyKey()), preconditionOf(request));
      if (STATUS_SUCCEEDED.equals(outcome.status().name())) {
        idempotencyGate.markSucceeded(request.idempotencyKey());
      } else if (STATUS_VERIFICATION_FAILED.equals(outcome.status().name())) {
        idempotencyGate.markFailed(request.idempotencyKey());
      }
      return outcome;
    } catch (RuntimeException exception) {
      idempotencyGate.markFailed(request.idempotencyKey());
      throw exception;
    }
  }

  /** 暴露审批工作流供控制面完成人工审批。 */
  public com.example.border.platform.action.ApprovalWorkflow approvals() {
    return engine.approvals();
  }

  /**
   * 审批通过后执行已挂起的动作。
   *
   * @param approvalId 审批单 id
   * @param request 动作请求
   * @param approver 审批人
   * @return 执行结果
   */
  public com.example.border.platform.action.ActionOutcome approveAndExecute(
      String approvalId, ActionRequest request, String approver) {
    return engine.approveAndExecute(
        approvalId, request, Map.of("trace_id", request.idempotencyKey()), approver);
  }

  /** 幂等重放结果，不重复执行业务动作。 */
  private com.example.border.platform.action.ActionOutcome replayOutcome(ActionRequest request) {
    String status = idempotencyGate.statusOf(request.idempotencyKey())
        .orElseThrow(() -> new com.example.border.platform.action.ActionException("幂等记录缺失"));
    com.example.border.platform.action.ActionStatus outcomeStatus =
        STATUS_VERIFICATION_FAILED.equals(status)
            ? com.example.border.platform.action.ActionStatus.VERIFICATION_FAILED
            : com.example.border.platform.action.ActionStatus.SUCCEEDED;
    return com.example.border.platform.action.ActionOutcome.of(
        outcomeStatus, OrderExceptionResultVerifier.expectedPayload(request));
  }

  /** 校验订单、工单及关联关系存在。 */
  private Precondition preconditionOf(ActionRequest request) {
    String orderCode = String.valueOf(request.params().get("order_code"));
    String ticketCode = String.valueOf(request.params().get("ticket_code"));
    return () -> {
      com.example.border.platform.runtime.instance.ObjectInstance order =
          store.findByBusinessKey("default", "ws-a", "oe_order", orderCode).orElse(null);
      com.example.border.platform.runtime.instance.ObjectInstance ticket =
          store.findByBusinessKey("default", "ws-a", "oe_order_exception_ticket", ticketCode)
              .orElse(null);
      if (order == null || ticket == null) {
        return false;
      }
      return store.findRelationshipsFrom("default", "ws-a", order.id()).stream()
          .anyMatch(relationship -> Objects.equals("ORDER_HAS_EXCEPTION",
              relationship.relationshipType())
              && Objects.equals(ticket.id(), relationship.toObjectId()));
    };
  }
}
