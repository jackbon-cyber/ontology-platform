package com.example.border.platform.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Action Engine 编排：风险评估、人工审批、结果验证与审计四段。
 *
 * <p>验收点：前置条件不满足时执行器不被调用；命中审批策略时暂停并生成审批单。
 */
class ActionEngineTest {

  @Test
  @DisplayName("前置条件不满足时执行器不被调用")
  void preconditionBlocksExecutor() {
    RecordingExecutor executor = new RecordingExecutor("ok");
    ActionEngine engine = new ActionEngine(
        executor, new RiskAssessor(), new ApprovalWorkflow(), new ResultVerifier(),
        new InMemoryActionAudit());
    ActionRequest request = request("low_risk", Map.of("amount", 100));

    assertThatThrownBy(() -> engine.execute(request, context(), () -> false))
        .isInstanceOf(ActionException.class)
        .hasMessageContaining("前置条件");
    assertThat(executor.calls).isEmpty();
  }

  @Test
  @DisplayName("命中审批策略时暂停并生成审批单")
  void highRiskRequiresApproval() {
    RecordingExecutor executor = new RecordingExecutor("ok");
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        executor, new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());

    ActionOutcome outcome = engine.execute(request("high_risk", Map.of("amount", 50000)),
        context(), () -> true);

    assertThat(outcome.status()).isEqualTo(ActionStatus.PENDING_APPROVAL);
    assertThat(outcome.approvalId()).isNotBlank();
    assertThat(executor.calls).isEmpty();
    assertThat(approvals.pending()).hasSize(1);
  }

  @Test
  @DisplayName("审批通过后执行器才被调用")
  void approvedExecution() {
    RecordingExecutor executor = new RecordingExecutor("done");
    ApprovalWorkflow approvals = new ApprovalWorkflow();
    ActionEngine engine = new ActionEngine(
        executor, new RiskAssessor(), approvals, new ResultVerifier(), new InMemoryActionAudit());
    ActionRequest request = request("high_risk", Map.of("amount", 50000));

    ActionOutcome pending = engine.execute(request, context(), () -> true);
    approvals.approve(pending.approvalId(), "approver-1");
    ActionOutcome approved = engine.approveAndExecute(
        pending.approvalId(), request, context(), "approver-1");

    assertThat(approved.status()).isEqualTo(ActionStatus.SUCCEEDED);
    assertThat(approved.result()).isEqualTo("done");
    assertThat(executor.calls).hasSize(1);
  }

  @Test
  @DisplayName("HTTP 200 但回查不存在时判失败")
  void verificationFailure() {
    RecordingExecutor executor = new RecordingExecutor("ok");
    ActionEngine engine = new ActionEngine(
        executor, new RiskAssessor(), new ApprovalWorkflow(),
        new ResultVerifier(target -> false), new InMemoryActionAudit());

    ActionOutcome outcome = engine.execute(
        request("low_risk", Map.of("amount", 100)), context(), () -> true);

    assertThat(outcome.status()).isEqualTo(ActionStatus.VERIFICATION_FAILED);
  }

  @Test
  @DisplayName("审计记录覆盖发起→校验→审批→执行→验证")
  void auditCoversFullChain() {
    InMemoryActionAudit audit = new InMemoryActionAudit();
    ActionEngine engine = new ActionEngine(
        new RecordingExecutor("ok"), new RiskAssessor(), new ApprovalWorkflow(),
        new ResultVerifier(), audit);

    engine.execute(request("low_risk", Map.of("amount", 100)), context(), () -> true);

    assertThat(audit.stages()).containsExactly(
        "INITIATED", "PRECONDITION_PASSED", "EXECUTED", "VERIFIED");
    assertThat(audit.traceId()).isEqualTo("trace-1");
  }

  private ActionRequest request(String actionId, Map<String, Object> params) {
    return new ActionRequest(actionId, "idem-1", params);
  }

  private Map<String, Object> context() {
    return Map.of("workspace_id", "ws-a", "operator", "user-1", "trace_id", "trace-1");
  }

  /** 测试用执行器。 */
  private static final class RecordingExecutor implements ActionExecutor {
    private final String result;
    private final List<ActionRequest> calls = new ArrayList<>();

    private RecordingExecutor(String result) {
      this.result = result;
    }

    @Override
    public ActionResult execute(ActionRequest request, Map<String, Object> context) {
      calls.add(request);
      return new ActionResult(result);
    }
  }
}
