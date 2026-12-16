package com.example.border.platform.app;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpResult;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agent 接入的 REST 入口。
 *
 * <p>这里不写业务逻辑：每个方法只做参数解包与委托，
 * 保证 REST、MCP、SDK 三条路径行为一致。
 */
@RestController
@RequestMapping("/api")
public class AgentApiController {

  private final BusinessService service;
  private final McpServer mcpServer;

  public AgentApiController(BusinessService service, McpServer mcpServer) {
    this.service = service;
    this.mcpServer = mcpServer;
  }

  /**
   * 构建上下文。
   *
   * @param body 请求参数：task、workspace_id、model_version
   * @return 上下文包
   */
  @PostMapping("/context/build")
  public ResponseEntity<ContextPackage> buildContext(@RequestBody Map<String, Object> body) {
    return ResponseEntity.ok(service.buildContext(body));
  }

  /**
   * 执行动作。
   *
   * @param body 请求参数：action_id、idempotency_key
   * @return 动作结果；高风险动作返回等待审批
   */
  @PostMapping("/actions/execute")
  public ResponseEntity<ActionOutcome> executeAction(@RequestBody Map<String, Object> body) {
    return ResponseEntity.ok(service.executeAction(body));
  }

  /**
   * 列出 MCP 标准工具。
   *
   * @return 工具名列表
   */
  @GetMapping("/mcp/tools")
  public ResponseEntity<List<String>> listTools() {
    return ResponseEntity.ok(mcpServer.listTools());
  }

  /**
   * 调用 MCP 工具。
   *
   * @param body 参数：tool、arguments
   * @return 调用结果
   */
  @PostMapping("/mcp/call")
  public ResponseEntity<McpResult> callTool(@RequestBody Map<String, Object> body) {
    String tool = String.valueOf(body.get("tool"));
    @SuppressWarnings("unchecked")
    Map<String, Object> arguments = body.get("arguments") instanceof Map<?, ?> map
        ? (Map<String, Object>) map
        : Map.of();
    return ResponseEntity.ok(mcpServer.call(tool, arguments));
  }
}
