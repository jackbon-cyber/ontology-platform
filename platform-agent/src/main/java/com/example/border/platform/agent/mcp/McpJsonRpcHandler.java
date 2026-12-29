// d:\myproject\ontology-platform\platform-agent\src\main\java\com\example\border\platform\agent\mcp\McpJsonRpcHandler.java
package com.example.border.platform.agent.mcp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 标准 MCP JSON-RPC 2.0 处理器 —— 协议适配层，不写业务逻辑。
 *
 * <p>支持 {@code initialize}、{@code ping}、{@code tools/list}、{@code tools/call}；
 * 未知方法返回 JSON-RPC 错误对象，无真实后端的工具显式失败，
 * 禁止用参数回显冒充成功（回显逻辑已在 {@link McpServer} 改为显式不支持）。
 */
public final class McpJsonRpcHandler {

  /** 协议版本。 */
  public static final String PROTOCOL_VERSION = "2024-11-05";

  /** 方法未找到。 */
  public static final int METHOD_NOT_FOUND = -32601;

  /** 参数非法。 */
  public static final int INVALID_PARAMS = -32602;

  /** 服务端错误（工具无真实后端等）。 */
  public static final int SERVER_ERROR = -32000;

  /** 请求结构非法。 */
  public static final int INVALID_REQUEST = -32600;

  private final McpServer mcpServer;
  private final Function<Map<String, Object>, Object> executeActionRouter;

  /**
   * 构造处理器。
   *
   * @param mcpServer MCP 服务
   */
  public McpJsonRpcHandler(McpServer mcpServer) {
    this(mcpServer, null);
  }

  /**
   * 构造处理器（带生产动作路由）。
   *
   * @param mcpServer MCP 服务
   * @param executeActionRouter 生产模式下 {@code execute_action} 的路由；返回 {@code null} 表示不接管
   */
  public McpJsonRpcHandler(McpServer mcpServer,
      Function<Map<String, Object>, Object> executeActionRouter) {
    if (mcpServer == null) {
      throw new IllegalArgumentException("MCP 服务不能为空");
    }
    this.mcpServer = mcpServer;
    this.executeActionRouter = executeActionRouter;
  }

  /**
   * 处理一条 JSON-RPC 请求。
   *
   * @param request 请求体（jsonrpc、id、method、params）
   * @return 响应体（jsonrpc、id、result 或 error）
   */
  public Map<String, Object> handle(Map<String, Object> request) {
    Object id = request == null ? null : request.get("id");
    if (request == null || !(request.get("method") instanceof String method)
        || method.isBlank()) {
      return error(id, INVALID_REQUEST, "请求缺少 method");
    }
    Map<String, Object> params = asMap(request.get("params"));
    try {
      Object result = dispatch(method, params);
      Map<String, Object> response = new LinkedHashMap<>();
      response.put("jsonrpc", "2.0");
      response.put("id", id);
      response.put("result", result);
      return response;
    } catch (MethodNotFoundException exception) {
      return error(id, METHOD_NOT_FOUND, "未知方法: " + exception.method);
    } catch (McpException exception) {
      String message = String.valueOf(exception.getMessage());
      int code = message.contains("尚无真实后端实现") ? SERVER_ERROR : INVALID_PARAMS;
      return error(id, code, message);
    } catch (RuntimeException exception) {
      return error(id, SERVER_ERROR, String.valueOf(exception.getMessage()));
    }
  }

  private Object dispatch(String method, Map<String, Object> params) {
    return switch (method) {
      case "initialize" -> initializeResult();
      case "ping" -> Map.of();
      case "tools/list" -> Map.of("tools", toolDescriptors());
      case "tools/call" -> callTool(params);
      default -> throw new MethodNotFoundException(method);
    };
  }

  private Map<String, Object> initializeResult() {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("protocolVersion", PROTOCOL_VERSION);
    result.put("serverInfo", Map.of("name", "ontology-platform", "version", "0.1.0"));
    result.put("capabilities", Map.of("tools", Map.of("listChanged", false)));
    return result;
  }

  private Object callTool(Map<String, Object> params) {
    String tool = String.valueOf(params.getOrDefault("name", ""));
    Map<String, Object> arguments = asMap(params.get("arguments"));
    if ("execute_action".equals(tool) && executeActionRouter != null) {
      Object routed = executeActionRouter.apply(arguments);
      if (routed != null) {
        return toolResult(routed);
      }
    }
    McpResult result = mcpServer.call(tool, arguments);
    if (!result.success()) {
      throw new McpException("MCP 工具调用未成功: " + tool);
    }
    return toolResult(result.data());
  }

  private Map<String, Object> toolResult(Object data) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("content", List.of(Map.of("type", "text", "text", String.valueOf(data))));
    result.put("structuredContent", data);
    result.put("isError", false);
    return result;
  }

  private List<Map<String, Object>> toolDescriptors() {
    List<Map<String, Object>> tools = new ArrayList<>();
    for (String name : McpServer.STANDARD_TOOLS) {
      Map<String, Object> tool = new LinkedHashMap<>();
      tool.put("name", name);
      tool.put("description", "ontology-platform MCP tool: " + name);
      tool.put("inputSchema", inputSchemaOf(name));
      tools.add(tool);
    }
    return tools;
  }

  private Map<String, Object> inputSchemaOf(String tool) {
    Map<String, Object> properties = new LinkedHashMap<>();
    switch (tool) {
      case "build_context" -> {
        properties.put("task", Map.of("type", "string"));
        properties.put("workspace_id", Map.of("type", "string"));
        properties.put("model_version", Map.of("type", "string"));
      }
      case "execute_action" -> {
        properties.put("action_id", Map.of("type", "string"));
        properties.put("idempotency_key", Map.of("type", "string"));
      }
      default -> properties.put("arguments", Map.of("type", "object"));
    }
    Map<String, Object> schema = new LinkedHashMap<>();
    schema.put("type", "object");
    schema.put("properties", properties);
    schema.put("additionalProperties", true);
    return schema;
  }

  private Map<String, Object> error(Object id, int code, String message) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("jsonrpc", "2.0");
    response.put("id", id);
    response.put("error", Map.of("code", code, "message", message));
    return response;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> asMap(Object value) {
    return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
  }

  /** 未知方法标记异常（在 handle 中已转错误对象，此处仅内部使用）。 */
  static final class MethodNotFoundException extends McpException {
    private static final long serialVersionUID = 1L;

    private final String method;

    MethodNotFoundException(String method) {
      super("METHOD_NOT_FOUND:" + method);
      this.method = method;
    }
  }
}
