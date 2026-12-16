package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * JDBC 连接器的通用实现。
 *
 * <p>用 H2 内存库充当真实数据库：连接、探活、读表、执行查询都是真跑 JDBC，
 * 而不是打桩。PostgreSQL / MySQL 连接器只覆盖方言差异，共用这段逻辑，
 * 因此这里测通即代表它们的主干是通的。
 */
class JdbcConnectorTest {

  private JdbcConnector connector;

  @BeforeEach
  void setUp() {
    connector = new JdbcConnector(
        "h2",
        () -> "jdbc:h2:mem:connector_test;DB_CLOSE_DELAY=-1",
        null,
        null) {
      @Override
      public ConnectorCapabilities getCapabilities() {
        return ConnectorCapabilities.full();
      }
    };
  }

  @AfterEach
  void tearDown() {
    connector.disconnect();
  }

  @Test
  @DisplayName("testConnection 成功时返回可用与数据库版本")
  void testConnectionReportsVersion() {
    ConnectionTestResult result = connector.testConnection();

    assertThat(result.success()).isTrue();
    assertThat(result.connectorType()).isEqualTo("h2");
    assertThat(result.databaseVersion()).isNotBlank();
  }

  @Test
  @DisplayName("testConnection 失败时返回可定位原因而不是抛异常")
  void testConnectionFailureIsDiagnosable() {
    JdbcConnector broken = new JdbcConnector(
        "postgresql",
        () -> "jdbc:postgresql://127.0.0.1:1/nonexistent",
        "nobody",
        "wrong") {
      @Override
      public ConnectorCapabilities getCapabilities() {
        return ConnectorCapabilities.readOnly();
      }
    };

    ConnectionTestResult result = broken.testConnection();

    assertThat(result.success()).isFalse();
    assertThat(result.reason()).isNotBlank();
    assertThat(result.databaseVersion()).isNull();
  }

  @Test
  @DisplayName("连接后可发现 schema 并读取表结构")
  void discoversSchemas() {
    connector.connect();
    connector.executeQuery("CREATE TABLE customer (id INT PRIMARY KEY, name VARCHAR(64))",
        Map.of());

    assertThat(connector.discoverSchemas()).isNotEmpty();
    SchemaDescriptor schema = connector.getSchema(connector.discoverSchemas().get(0));
    assertThat(schema.tables()).extracting(TableDescriptor::name).contains("CUSTOMER");
    assertThat(schema.findTable("CUSTOMER").orElseThrow().columns())
        .extracting(ColumnDescriptor::name)
        .contains("ID", "NAME");
  }

  @Test
  @DisplayName("readData 按请求读取指定表的行")
  void readsData() {
    connector.connect();
    connector.executeQuery("CREATE TABLE orders (id INT, amount INT)", Map.of());
    connector.executeQuery("INSERT INTO orders VALUES (1, 100), (2, 250)", Map.of());

    List<Map<String, Object>> rows = connector.readData(new ReadRequest("ORDERS", List.of(), 100, 0));

    assertThat(rows).hasSize(2);
    assertThat(rows.get(0)).containsKeys("ID", "AMOUNT");
  }

  @Test
  @DisplayName("readData 支持列裁剪与行数上限")
  void readDataHonorsProjectionAndLimit() {
    connector.connect();
    connector.executeQuery("CREATE TABLE t (id INT, a INT, b INT)", Map.of());
    connector.executeQuery("INSERT INTO t VALUES (1, 10, 20), (2, 11, 21), (3, 12, 22)", Map.of());

    List<Map<String, Object>> rows = connector.readData(new ReadRequest("T", List.of("ID"), 2, 0));

    assertThat(rows).hasSize(2);
    assertThat(rows.get(0)).containsOnlyKeys("ID");
  }

  @Test
  @DisplayName("executeQuery 返回列与行，可带回参数")
  void executeQueryReturnsColumnsAndRows() {
    connector.connect();
    connector.executeQuery("CREATE TABLE p (id INT, name VARCHAR(32))", Map.of());
    connector.executeQuery("INSERT INTO p VALUES (1, 'a')", Map.of());

    QueryResult result =
        connector.executeQuery("SELECT id, name FROM p WHERE id = :id", Map.of("id", 1));

    assertThat(result.columns()).containsExactly("ID", "NAME");
    assertThat(result.rows()).hasSize(1);
    assertThat(result.rows().get(0)).containsEntry("NAME", "a");
  }

  @Test
  @DisplayName("未连接时健康状态为不可用且带原因")
  void healthBeforeConnect() {
    assertThat(connector.getHealthStatus().available()).isFalse();
    assertThat(connector.getHealthStatus().reason()).isNotBlank();
  }

  @Test
  @DisplayName("连接后健康状态为可用，断开后回到不可用")
  void healthFollowsConnection() {
    connector.connect();
    assertThat(connector.getHealthStatus().available()).isTrue();

    connector.disconnect();
    assertThat(connector.getHealthStatus().available()).isFalse();
  }
}
