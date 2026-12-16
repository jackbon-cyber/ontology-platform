package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REST API 连接器。
 *
 * <p>验收点：REST 分页、鉴权、超时可配置；不可用时给出可定位原因；
 * 不依赖真实网络即可验证行为。
 */
class RestConnectorTest {

  @Test
  @DisplayName("REST 连接器声明只读能力与类型")
  void declaresTypeAndCapabilities() {
    RestConnector connector = new RestConnector(
        RestConnectorConfig.of("https://api.example.com", "/customers"));

    assertThat(connector.getType()).isEqualTo("rest");
    assertThat(connector.getCapabilities().supportsWrite()).isFalse();
    assertThat(connector.getCapabilities().supportsTransaction()).isFalse();
    assertThat(connector.getCapabilities().supportsPagination()).isTrue();
  }

  @Test
  @DisplayName("配置可指定分页参数、鉴权头与超时")
  void configurablePaginationAuthAndTimeout() {
    RestConnectorConfig config = RestConnectorConfig.of("https://api.example.com", "/customers")
        .withPageParam("pageNo")
        .withSizeParam("pageSize")
        .withPageSize(50)
        .withBearerToken("token-123")
        .withTimeoutMillis(3000);

    assertThat(config.pageParam()).isEqualTo("pageNo");
    assertThat(config.sizeParam()).isEqualTo("pageSize");
    assertThat(config.pageSize()).isEqualTo(50);
    assertThat(config.authHeader()).isEqualTo("Authorization");
    assertThat(config.authValue()).isEqualTo("Bearer token-123");
    assertThat(config.timeoutMillis()).isEqualTo(3000);
  }

  @Test
  @DisplayName("testConnection 对不可达地址返回失败原因，不抛异常")
  void unreachableEndpointIsReported() {
    RestConnector connector = new RestConnector(
        RestConnectorConfig.of("http://127.0.0.1:1", "/health").withTimeoutMillis(200));

    ConnectionTestResult result = connector.testConnection();

    assertThat(result.success()).isFalse();
    assertThat(result.reason()).isNotBlank();
    assertThat(result.databaseVersion()).isNull();
  }

  @Test
  @DisplayName("读取数据时按配置生成分页参数")
  void readDataBuildsPagedRequest() {
    RestConnectorConfig config = RestConnectorConfig.of("https://api.example.com", "/customers")
        .withPageParam("page")
        .withSizeParam("size")
        .withPageSize(25);
    RestConnector connector = new RestConnector(config, request -> {
      assertThat(request.url()).contains("page=1").contains("size=25");
      assertThat(request.method()).isEqualTo("GET");
      return new RestResponse(200, "[]");
    });

    connector.connect();
    connector.readData(new ReadRequest("customers", List.of(), 25, 0));
  }

  @Test
  @DisplayName("分页偏移换算成页码：offset=50、size=25 → page=3")
  void offsetConvertsToPageNumber() {
    RestConnectorConfig config = RestConnectorConfig.of("https://api.example.com", "/customers")
        .withPageSize(25);
    RestConnector connector = new RestConnector(config, request -> {
      assertThat(request.url()).contains("page=3");
      return new RestResponse(200, "[]");
    });

    connector.connect();
    connector.readData(new ReadRequest("customers", List.of(), 25, 50));
  }

  @Test
  @DisplayName("鉴权头被附加到请求上")
  void authHeaderIsAttached() {
    RestConnectorConfig config = RestConnectorConfig.of("https://api.example.com", "/customers")
        .withBearerToken("secret");
    RestConnector connector = new RestConnector(config, request -> {
      assertThat(request.headers()).containsEntry("Authorization", "Bearer secret");
      return new RestResponse(200, "[]");
    });

    connector.connect();
    connector.readData(new ReadRequest("customers", List.of(), 10, 0));
  }

  @Test
  @DisplayName("HTTP 4xx/5xx 记为明确错误而不是空结果")
  void httpErrorsAreReported() {
    RestConnector connector = new RestConnector(
        RestConnectorConfig.of("https://api.example.com", "/customers"),
        request -> new RestResponse(503, "service unavailable"));
    connector.connect();

    assertThatThrownBy(() -> connector.readData(new ReadRequest("customers", List.of(), 10, 0)))
        .isInstanceOf(ConnectorException.class)
        .hasMessageContaining("503");
  }

  @Test
  @DisplayName("连接后健康状态为可用")
  void healthAfterConnect() {
    RestConnector connector = new RestConnector(
        RestConnectorConfig.of("https://api.example.com", "/customers"));

    assertThat(connector.getHealthStatus().available()).isFalse();
    connector.connect();
    assertThat(connector.getHealthStatus().available()).isTrue();
  }
}
