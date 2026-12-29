package com.example.border.platform.app;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.agent.mcp.BusinessService;
import com.example.border.platform.agent.mcp.McpJsonRpcHandler;
import com.example.border.platform.agent.mcp.McpServer;
import com.example.border.platform.context.pipeline.ContextPackage;
import com.example.border.platform.app.security.ProductionAuthorizationInterceptor;
import com.example.border.platform.app.security.ProductionAuthorizationPolicy;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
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
 * 保证 REST、MCP、SDK 三条路径行为一致；生产路径动作按动作标识路由到
 * 带持久化幂等与回读验证的编排器，避免与旧开发模式引擎混淆。
 */
@RestController
@RequestMapping("/api")
public class AgentApiController {

  /** 订单异常生产动作标识。 */
  private static final String RESOLVE_ORDER_EXCEPTION = "resolveOrderException";

  /** 租户声明字段名。 */
  private static final String TENANT_FIELD = "tenant";

  private final BusinessService service;
  private final McpServer mcpServer;
  private final McpJsonRpcHandler jsonRpcHandler;
  private final OrderExceptionActionCoordinatorProvider actionProvider;
  private final ProductionAuthorizationPolicy productionPolicy;

  /**
   * 构造控制器。
   *
   * @param service 业务服务
   * @param mcpServer MCP 服务
   * @param actionProvider 订单异常生产编排器提供者（可为 null）
   * @param productionPolicy 生产鉴权策略（仅生产模式注入）
   */
  @Autowired
  public AgentApiController(BusinessService service, McpServer mcpServer,
      @Autowired(required = false) McpJsonRpcHandler jsonRpcHandler,
      @Autowired(required = false) OrderExceptionActionCoordinatorProvider actionProvider,
      @Autowired(required = false) ProductionAuthorizationPolicy productionPolicy) {
    this.service = service;
    this.mcpServer = mcpServer;
    this.jsonRpcHandler = jsonRpcHandler != null ? jsonRpcHandler : new McpJsonRpcHandler(mcpServer);
    this.actionProvider = actionProvider;
    this.productionPolicy = productionPolicy;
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
   * @param request HTTP 请求（携带已验证声明）
   * @return 动作结果；订单异常动作走带幂等与回读的生产链
   */
  @PostMapping("/actions/execute")
  public ResponseEntity<ActionOutcome> executeAction(
      @RequestBody Map<String, Object> body, HttpServletRequest request) {
    enforceTenantScope(body, request);
    if (RESOLVE_ORDER_EXCEPTION.equals(String.valueOf(body.get("action_id")))
        && actionProvider != null && actionProvider.coordinator() != null) {
      return ResponseEntity.ok(actionProvider.coordinator().execute(
          new ActionRequest(
              RESOLVE_ORDER_EXCEPTION,
              String.valueOf(body.getOrDefault("idempotency_key", "")),
              body)));
    }
    return ResponseEntity.ok(service.executeAction(body));
  }

  /**
   * 生产模式下强制校验请求体租户与已验证令牌声明一致。
   *
   * <p>防止合法低权主体通过篡改请求体中的 tenant 访问其他租户的订单实例。
   */
  private void enforceTenantScope(Map<String, Object> body, HttpServletRequest request) {
    if (productionPolicy == null || !body.containsKey(TENANT_FIELD)) {
      return;
    }
    Object claims = request.getAttribute(ProductionAuthorizationInterceptor.CLAIMS_ATTRIBUTE);
    if (!(claims instanceof Map<?, ?> verified)) {
      throw new SecurityException("缺少已验证身份声明");
    }
    String declaredTenant = String.valueOf(verified.get("tenant"));
    if (!declaredTenant.equals(String.valueOf(body.get(TENANT_FIELD)))) {
      throw new SecurityException("跨租户动作请求被拒绝");
    }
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
  public ResponseEntity<Object> callTool(@RequestBody Map<String, Object> body) {
    String tool = String.valueOf(body.get("tool"));
    @SuppressWarnings("unchecked")
    Map<String, Object> arguments = body.get("arguments") instanceof Map<?, ?> map
        ? (Map<String, Object>) map
        : Map.of();
    return ResponseEntity.ok(mcpServer.call(tool, arguments));
  }

  /**
   * 标准 MCP JSON-RPC 2.0 入口。
   *
   * <p>为什么保留 REST 包装：既有客户端按 {@code /api/mcp/call} 接入，契约不得破坏；
   * 标准客户端（SDK/IDE）按本端点接入。两者委托同一 {@link McpServer}，
   * 生产模式下 {@code execute_action} 由处理器内的路由接管到幂等编排器。
   *
   * @param body JSON-RPC 请求体（jsonrpc、id、method、params）
   * @param request HTTP 请求（携带已验证声明）
   * @return JSON-RPC 响应体
   */
  @PostMapping("/mcp/jsonrpc")
  public ResponseEntity<Map<String, Object>> jsonRpc(
      @RequestBody Map<String, Object> body, HttpServletRequest request) {
    enforceTenantScope(body, request);
    return ResponseEntity.ok(jsonRpcHandler.handle(body));
  }
}
