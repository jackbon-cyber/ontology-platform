package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Connector 统一接口。
 *
 * <p>规格要求所有连接器实现同一组方法，且「新增数据源类型不需改本体核心」。
 * 这里用契约测试钉住接口形状：任何新实现只要通过同一组断言就能接入。
 */
class OntologyConnectorContractTest {

  /** 一个最小的假实现，用来验证接口本身是可实现的。 */
  private static final class FakeConnector implements OntologyConnector {
    private boolean connected;

    @Override
    public void connect() {
      connected = true;
    }

    @Override
    public void disconnect() {
      connected = false;
    }

    @Override
    public ConnectionTestResult testConnection() {
      return ConnectionTestResult.ok(getType(), "fake 1.0");
    }

    @Override
    public List<String> discoverSchemas() {
      return connected ? List.of("public") : List.of();
    }

    @Override
    public SchemaDescriptor getSchema(String schema) {
      return new SchemaDescriptor(schema, List.of());
    }

    @Override
    public List<Map<String, Object>> readData(ReadRequest request) {
      return List.of();
    }

    @Override
    public QueryResult executeQuery(String query, Map<String, Object> parameters) {
      return QueryResult.empty();
    }

    @Override
    public ConnectorCapabilities getCapabilities() {
      return ConnectorCapabilities.readOnly();
    }

    @Override
    public HealthStatus getHealthStatus() {
      return connected ? HealthStatus.healthy() : HealthStatus.unavailable("未连接");
    }

    @Override
    public String getType() {
      return "fake";
    }
  }

  @Test
  @DisplayName("接口可被实现且各方法可调用")
  void interfaceIsImplementable() {
    OntologyConnector connector = new FakeConnector();

    assertThat(connector.getHealthStatus().available()).isFalse();
    connector.connect();
    assertThat(connector.getHealthStatus().available()).isTrue();
    assertThat(connector.discoverSchemas()).containsExactly("public");
    connector.disconnect();
    assertThat(connector.getHealthStatus().available()).isFalse();
  }

  @Test
  @DisplayName("连接成功时 testConnection 带上版本信息")
  void testConnectionReportsVersion() {
    ConnectionTestResult result = new FakeConnector().testConnection();

    assertThat(result.success()).isTrue();
    assertThat(result.databaseVersion()).isEqualTo("fake 1.0");
  }

  @Test
  @DisplayName("连接失败时给出可定位的原因，而不是空结果")
  void failureCarriesReason() {
    ConnectionTestResult result =
        ConnectionTestResult.failure("postgresql", "鉴权失败：用户名或密码不正确");

    assertThat(result.success()).isFalse();
    assertThat(result.reason()).contains("鉴权失败");
    assertThat(result.databaseVersion()).isNull();
  }

  @Test
  @DisplayName("能力声明可表达是否支持写入与事务")
  void capabilitiesExpressWriteSupport() {
    ConnectorCapabilities readOnly = ConnectorCapabilities.readOnly();
    assertThat(readOnly.supportsWrite()).isFalse();
    assertThat(readOnly.supportsTransaction()).isFalse();

    ConnectorCapabilities full = ConnectorCapabilities.full();
    assertThat(full.supportsWrite()).isTrue();
    assertThat(full.supportsTransaction()).isTrue();
  }
}
