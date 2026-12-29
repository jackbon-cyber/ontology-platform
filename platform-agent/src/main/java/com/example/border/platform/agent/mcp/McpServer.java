package com.example.border.platform.agent.mcp;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MCP Server：只做协议适配（工具枚举、参数转换、结果包装）。
 *
 * <p>12 个标准工具是 Agent 访问的统一入口；真正的业务能力全部委托
 * {@link BusinessService}，避免 REST/MCP/SDK 三份实现逐渐分叉。
 */
public class McpServer {

  /** 12 个标准工具。 */
  public static final List<String> STANDARD_TOOLS = List.of(
      "query_objects", "get_object", "traverse_graph", "compute_metric",
      "evaluate_rule", "transition_state", "execute_action", "build_context",
      "list_object_types", "profile_data", "resolve_identity", "get_model_diff");

  private static final Set<String> TOOL_SET = Set.copyOf(STANDARD_TOOLS);

  private final BusinessService service;

  public McpServer(BusinessService service) {
    if (service == null) {
      throw new IllegalArgumentException("业务服务不能为空");
    }
    this.service = service;
  }

  /** 列出全部标准工具。 */
  public List<String> listTools() {
    return STANDARD_TOOLS;
  }

  /**
   * 调用工具。
   *
   * @param tool 工具名
   * @param arguments 参数
   * @return 调用结果
   * @throws McpException 工具不存在
   */
  public McpResult call(String tool, Map<String, Object> arguments) {
    if (!TOOL_SET.contains(tool)) {
      throw new McpException("未知 MCP 工具: " + tool);
    }
    // 参数转换只做透传；语义校验属于业务服务，协议层不重复实现。
    // 无真实后端的工具显式失败，禁止用参数回显冒充成功。
    return switch (tool) {
      case "build_context" -> new McpResult(true, service.buildContext(arguments));
      case "execute_action" -> new McpResult(true, service.executeAction(arguments));
      default -> throw new McpException("MCP 工具尚无真实后端实现: " + tool);
    };
  }
}
