package com.example.border.platform.app;

import com.example.border.platform.action.ActionEngine;
import com.example.border.platform.action.ActionExecutor;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.action.Precondition;
import com.example.border.platform.action.ResultVerifier;
import com.example.border.platform.action.RiskAssessor;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.agent.registry.AgentRegistry;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.context.pipeline.ContextPipeline;
import com.example.border.platform.context.pipeline.ContextRequest;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * 平台服务入口。
 *
 * <p>REST、MCP 与 SDK 共用同一个 {@link BusinessService} 实现，
 * 避免三套入口各自实现业务语义而逐渐分叉。
 */
@SpringBootApplication
public class OntologyPlatformApplication {

  /** 服务默认的模型版本；生产由配置覆盖。 */
  public static final String DEFAULT_MODEL_VERSION = "ontology-v3";

  /** Agent 标识。 */
  public static final String AGENT_ID = "agent-platform";

  /** Workspace 标识。 */
  public static final String WORKSPACE_ID = "ws-a";

  /**
   * 启动服务。
   *
   * @param args 命令行参数
   */
  public static void main(String[] args) {
    SpringApplication.run(OntologyPlatformApplication.class, args);
  }

  /** 上下文流水线。 */
  @Bean
  public ContextPipeline contextPipeline() {
    return new ContextPipeline();
  }

  /** Agent 注册表：默认 Agent 先注册，权限为空（默认拒绝）。 */
  @Bean
  public AgentRegistry agentRegistry() {
    AgentRegistry registry = new AgentRegistry();
    registry.register(AGENT_ID, WORKSPACE_ID);
    return registry;
  }

  /** 动作审计。 */
  @Bean
  public InMemoryActionAudit actionAudit() {
    return new InMemoryActionAudit();
  }

  /** 审批工作流。 */
  @Bean
  public ApprovalWorkflow approvalWorkflow() {
    return new ApprovalWorkflow();
  }

  /** 动作引擎；执行器为记录型实现，真实下游由部署配置注入。 */
  @Bean
  public ActionEngine actionEngine(
      InMemoryActionAudit audit, ApprovalWorkflow approvals) {
    ActionExecutor executor = (ActionRequest request, Map<String, Object> context) ->
        new ActionResult(Map.of("action_id", request.actionId(), "executed", true));
    return new ActionEngine(
        executor, new RiskAssessor(), approvals, new ResultVerifier(), audit);
  }

  /** 业务服务唯一实现。 */
  @Bean
  public BusinessService businessService(
      ContextPipeline pipeline, ActionEngine engine) {
    return new BusinessService() {
      @Override
      public ContextPackage buildContext(Map<String, Object> arguments) {
        ContextRequest request = new ContextRequest(
            String.valueOf(arguments.getOrDefault("workspace_id", WORKSPACE_ID)),
            String.valueOf(arguments.getOrDefault("task", "")),
            String.valueOf(arguments.getOrDefault("model_version", DEFAULT_MODEL_VERSION)),
            arguments);
        return pipeline.build(request);
      }

      @Override
      public ActionOutcome executeAction(Map<String, Object> arguments) {
        ActionRequest request = new ActionRequest(
            String.valueOf(arguments.get("action_id")),
            String.valueOf(arguments.getOrDefault("idempotency_key", "")),
            arguments);
        Precondition precondition = () -> true;
        return engine.execute(
            request, Map.of("trace_id", String.valueOf(arguments.getOrDefault("trace_id", ""))),
            precondition);
      }
    };
  }

  /** MCP Server：只做协议适配，业务全部委托 BusinessService。 */
  @Bean
  public McpServer mcpServer(BusinessService service) {
    return new McpServer(service);
  }
}
