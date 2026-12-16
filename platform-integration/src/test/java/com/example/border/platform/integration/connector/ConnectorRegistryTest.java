package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 连接器注册机制。
 *
 * <p>规格的验收点是「新增连接器不需修改 ontology-core」。因此注册表是
 * 平台层的开放集合：按类型注册与查找，核心代码不认识任何具体实现。
 */
class ConnectorRegistryTest {

  @Test
  @DisplayName("按类型注册后可取回同一实例")
  void registerAndLookup() {
    ConnectorRegistry registry = new ConnectorRegistry();
    StubConnector connector = new StubConnector("postgresql");
    registry.register(connector);

    assertThat(registry.find("postgresql")).containsSame(connector);
  }

  @Test
  @DisplayName("未注册的类型返回空而不是抛错")
  void unknownTypeIsEmpty() {
    ConnectorRegistry registry = new ConnectorRegistry();

    assertThat(registry.find("oracle")).isEmpty();
  }

  @Test
  @DisplayName("类型重复注册直接报错，避免静默覆盖")
  void duplicateTypeIsRejected() {
    ConnectorRegistry registry = new ConnectorRegistry();
    registry.register(new StubConnector("mysql"));

    org.assertj.core.api.Assertions
        .assertThatThrownBy(() -> registry.register(new StubConnector("mysql")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("mysql");
  }

  @Test
  @DisplayName("可列出全部已注册类型")
  void listsRegisteredTypes() {
    ConnectorRegistry registry = new ConnectorRegistry();
    registry.register(new StubConnector("postgresql"));
    registry.register(new StubConnector("mysql"));

    assertThat(registry.types()).containsExactly("postgresql", "mysql");
  }

  /** 只关心注册表的测试替身。 */
  private static final class StubConnector implements OntologyConnector {
    private final String type;

    private StubConnector(String type) {
      this.type = type;
    }

    @Override
    public void connect() {
    }

    @Override
    public void disconnect() {
    }

    @Override
    public ConnectionTestResult testConnection() {
      return ConnectionTestResult.ok(type, type + " version");
    }

    @Override
    public java.util.List<String> discoverSchemas() {
      return java.util.List.of();
    }

    @Override
    public SchemaDescriptor getSchema(String schema) {
      return new SchemaDescriptor(schema, java.util.List.of());
    }

    @Override
    public java.util.List<Map<String, Object>> readData(ReadRequest request) {
      return java.util.List.of();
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
      return HealthStatus.healthy();
    }

    @Override
    public String getType() {
      return type;
    }
  }
}
