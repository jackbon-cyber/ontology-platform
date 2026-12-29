// d:\myproject\ontology-platform\platform-agent\src\test\java\com\example\border\platform\agent\mcp\McpJsonRpcHandlerTest.java
package com.example.border.platform.agent.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionStatus;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 标准 MCP JSON-RPC 2.0 处理器测试：tools/list 带 schema、真实工具委托、无后端显式失败、未知方法错误对象。 */
class McpJsonRpcHandlerTest {

  private McpJsonRpcHandler handler() {
    return new McpJsonRpcHandler(new McpServer(new StubBusinessService()));
  }

  @Test
  @DisplayName("tools/list 返回 12 个工具且每个带 inputSchema")
  void toolsListCarriesSchema() {
    Map<String, Object> response = handler().handle(Map.of(
        "jsonrpc", "2.0", "id", 1, "method", "tools/list", "params", Map.of()));

    assertThat(response).containsEntry("id", 1);
    @SuppressWarnings("unchecked")
    Map<String, Object> result = (Map<String, Object>) response.get("result");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> tools = (List<Map<String, Object>>) result.get("tools");
    assertThat(tools).hasSize(12);
    assertThat(tools).allSatisfy(tool -> assertThat(tool)
        .containsKey("name").containsKey("inputSchema"));
  }

  @Test
  @DisplayName("tools/call build_context 委托真实业务服务")
  void callBuildContextDelegates() {
    Map<String, Object> response = handler().handle(Map.of(
        "jsonrpc", "2.0", "id", 2, "method", "tools/call",
        "params", Map.of("name", "build_context", "arguments", Map.of("task", "查询客户"))));

    assertThat(response).containsKey("result").doesNotContainKey("error");
  }

  @Test
  @DisplayName("无真实后端工具显式失败，不回显参数冒充成功")
  void noBackendToolFailsExplicitly() {
    Map<String, Object> response = handler().handle(Map.of(
        "jsonrpc", "2.0", "id", 3, "method", "tools/call",
        "params", Map.of("name", "query_objects", "arguments", Map.of("secret", "x"))));

    assertThat(response).containsKey("error");
    @SuppressWarnings("unchecked")
    Map<String, Object> error = (Map<String, Object>) response.get("error");
    assertThat(String.valueOf(error.get("message"))).contains("尚无真实后端实现");
    assertThat(String.valueOf(response)).doesNotContain("secret");
  }

  @Test
  @DisplayName("未知方法返回 JSON-RPC 错误对象")
  void unknownMethodReturnsErrorObject() {
    Map<String, Object> response = handler().handle(Map.of(
        "jsonrpc", "2.0", "id", 4, "method", "no/such", "params", Map.of()));

    @SuppressWarnings("unchecked")
    Map<String, Object> error = (Map<String, Object>) response.get("error");
    assertThat(error).containsEntry("code", McpJsonRpcHandler.METHOD_NOT_FOUND);
  }

  @Test
  @DisplayName("initialize 返回协议版本")
  void initializeReturnsProtocolVersion() {
    Map<String, Object> response = handler().handle(Map.of(
        "jsonrpc", "2.0", "id", 5, "method", "initialize", "params", Map.of()));

    @SuppressWarnings("unchecked")
    Map<String, Object> result = (Map<String, Object>) response.get("result");
    assertThat(result).containsEntry("protocolVersion", McpJsonRpcHandler.PROTOCOL_VERSION);
  }

  /** 业务服务桩。 */
  static class StubBusinessService implements BusinessService {
    @Override
    public ContextPackage buildContext(Map<String, Object> arguments) {
      return null;
    }

    @Override
    public ActionOutcome executeAction(Map<String, Object> arguments) {
      return ActionOutcome.of(ActionStatus.SUCCEEDED, "done");
    }
  }
}
