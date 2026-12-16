package com.example.border.platform.action;

import java.util.Map;

/**
 * Action Engine：前置校验 → 风险评估 → （审批）→ 执行 → 结果验证 → 审计。
 *
 * <p>执行器只负责真正调用外部系统，治理逻辑全部在外层：
 * 这样「前置条件不满足时执行器不被调用」是可断言的，而不是靠约定。
 */
public class ActionEngine {

  private static final String STAGE_INITIATED = "INITIATED";
  private static final String STAGE_PRECONDITION = "PRECONDITION_PASSED";
  private static final String STAGE_EXECUTED = "EXECUTED";
  private static final String STAGE_VERIFIED = "VERIFIED";

  private final ActionExecutor executor;
  private final RiskAssessor assessor;
  private final ApprovalWorkflow approvals;
  private final ResultVerifier verifier;
  private final InMemoryActionAudit audit;

  public ActionEngine(
      ActionExecutor executor, RiskAssessor assessor, ApprovalWorkflow approvals,
      ResultVerifier verifier, InMemoryActionAudit audit) {
    this.executor = executor;
    this.assessor = assessor;
    this.approvals = approvals;
    this.verifier = verifier;
    this.audit = audit;
  }

  /**
   * 执行动作。
   *
   * @param request 请求
   * @param context 上下文
   * @param precondition 前置条件
   * @return 结果；高风险时返回等待审批
   */
  public ActionOutcome execute(
      ActionRequest request, Map<String, Object> context, Precondition precondition) {
    String traceId = String.valueOf(context.getOrDefault("trace_id", ""));
    audit.record(STAGE_INITIATED, traceId);
    if (!precondition.satisfied()) {
      throw new ActionException("前置条件不满足，执行器未被调用: " + request.actionId());
    }
    audit.record(STAGE_PRECONDITION, traceId);
    if (assessor.assess(request) == RiskLevel.HIGH) {
      return ActionOutcome.pending(approvals.create(request.actionId()));
    }
    return executeApproved(request, context, traceId);
  }

  /**
   * 当前审批工作流。
   *
   * <p>高风险执行时审批单由引擎创建；审批人必须在同一实例上批准，
   * 否则 approveAndExecute 会拒绝执行。暴露工作流是为了让编排层完成人工审批环节。
   *
   * @return 引擎持有的审批工作流
   */
  public ApprovalWorkflow approvals() {
    return approvals;
  }

  /**
   * 审批通过后执行。
   *
   * @param approvalId 审批单 id
   * @param request 原请求
   * @param context 上下文
   * @param approver 审批人
   * @return 执行结果
   */
  public ActionOutcome approveAndExecute(
      String approvalId, ActionRequest request, Map<String, Object> context, String approver) {
    if (!approvals.isApproved(approvalId)) {
      throw new ActionException("审批尚未通过，外部系统不得被调用: " + approvalId);
    }
    return executeApproved(request, context, String.valueOf(context.getOrDefault("trace_id", "")));
  }

  private ActionOutcome executeApproved(
      ActionRequest request, Map<String, Object> context, String traceId) {
    ActionResult result = executor.execute(request, context);
    audit.record(STAGE_EXECUTED, traceId);
    boolean verified = verifier.verify(result);
    if (verified) {
      audit.record(STAGE_VERIFIED, traceId);
      return ActionOutcome.of(ActionStatus.SUCCEEDED, result.value());
    }
    return ActionOutcome.of(ActionStatus.VERIFICATION_FAILED, result.value());
  }
}
