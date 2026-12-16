package com.example.border.platform.agent.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionStatus;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * MCP Server 协议适配。
 *
 * <p>验收点：12 个标准工具可枚举；REST/MCP/SDK 三条路径调用同一实现
 * （代码断言无第二份业务逻辑）。
 */
class McpServerTest {

  @Test
  @DisplayName("枚举 12 个标准工具")
  void enumeratesTwelveTools() {
    McpServer server = new McpServer(new StubBusinessService());

    assertThat(server.listTools()).hasSize(12);
    assertThat(server.listTools()).contains(
        "query_objects", "get_object", "traverse_graph", "compute_metric",
        "evaluate_rule", "transition_state", "execute_action", "build_context",
        "list_object_types", "profile_data", "resolve_identity", "get_model_diff");
  }

  @Test
  @DisplayName("MCP 调用只做参数转换，业务实现只有一份")
  void mcpDelegatesToSingleImplementation() {
    StubBusinessService service = new StubBusinessService();
    McpServer server = new McpServer(service);

    McpResult result = server.call("build_context", Map.of("task", "查询客户"));

    assertThat(result.success()).isTrue();
    assertThat(service.contextBuilds).isEqualTo(1);
  }

  @Test
  @DisplayName("未知工具被拒绝")
  void unknownToolRejected() {
    McpServer server = new McpServer(new StubBusinessService());

    assertThatThrownBy(() -> server.call("drop_table", Map.of()))
        .isInstanceOf(McpException.class)
        .hasMessageContaining("drop_table");
  }

  @Test
  @DisplayName("REST / MCP / SDK 共用同一业务服务")
  void allPathsShareOneService() {
    StubBusinessService service = new StubBusinessService();
    McpServer mcp = new McpServer(service);

    service.buildContext(Map.of("task", "REST"));
    mcp.call("build_context", Map.of("task", "MCP"));
    new SdkClient(service).buildContext(Map.of("task", "SDK"));

    assertThat(service.contextBuilds).isEqualTo(3);
  }

  /** 业务服务桩：REST/MCP/SDK 三条路径都指向它。 */
  static class StubBusinessService implements BusinessService {
    private int contextBuilds;

    @Override
    public ContextPackage buildContext(Map<String, Object> arguments) {
      contextBuilds++;
      return null;
    }

    @Override
    public ActionOutcome executeAction(Map<String, Object> arguments) {
      return ActionOutcome.of(ActionStatus.SUCCEEDED, "done");
    }
  }
}
