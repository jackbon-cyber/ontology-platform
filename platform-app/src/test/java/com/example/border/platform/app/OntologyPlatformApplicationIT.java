package com.example.border.platform.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import java.util.List;
import java.util.Map;

/**
 * 真实启动服务的冒烟测试。
 *
 * <p>使用随机端口真实启动内嵌容器，通过 HTTP 调用验证：
 * 服务能起来、REST 入口生效、MCP 与 REST 共用同一业务服务。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OntologyPlatformApplicationIT {

  @LocalServerPort
  private int port;

  @Autowired
  private TestRestTemplate restTemplate;

  /** 写操作需要可写身份，见 {@link ActorHeaders}。 */
  @org.junit.jupiter.api.BeforeEach
  void authenticateAsEditor() {
    ActorHeaders.withEditor(restTemplate);
  }

  @Test
  @DisplayName("服务真实启动并响应上下文构建请求")
  void buildsContextOverHttp() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        "http://127.0.0.1:" + port + "/api/context/build",
        Map.of("task", "找出华东高风险客户", "workspace_id", "ws-a"),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsEntry("workspaceId", "ws-a");
    assertThat(response.getBody()).containsEntry("modelVersion", "ontology-v3");
    List<?> stages = (List<?>) response.getBody().get("stages");
    assertThat(stages).hasSize(9);
  }

  @Test
  @DisplayName("MCP 标准工具可通过 REST 列出")
  void listsMcpTools() {
    ResponseEntity<List> response =
        restTemplate.getForEntity("http://127.0.0.1:" + port + "/api/mcp/tools", List.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).contains("build_context", "execute_action");
    assertThat(response.getBody()).hasSize(12);
  }

  @Test
  @DisplayName("MCP 工具调用走同一业务服务")
  void callsMcpTool() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        "http://127.0.0.1:" + port + "/api/mcp/call",
        Map.of("tool", "build_context",
            "arguments", Map.of("task", "分析客户", "workspace_id", "ws-a")),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsEntry("success", true);
  }

  @Test
  @DisplayName("动作执行端点真实响应")
  void executesActionOverHttp() {
    ResponseEntity<Map> response = restTemplate.postForEntity(
        "http://127.0.0.1:" + port + "/api/actions/execute",
        Map.of("action_id", "CreateFollowUp", "idempotency_key", "key-1"),
        Map.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).containsKey("status");
  }
}
