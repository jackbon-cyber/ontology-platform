package com.example.border.platform.integration.connector;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * PostgreSQL / MySQL 连接器的方言差异。
 *
 * <p>不连真实数据库：这里只验证各连接器声明的类型、默认端口、JDBC URL 拼装
 * 与能力声明。真实连通性由 {@link JdbcConnectorTest} 在 H2 上覆盖主干逻辑。
 */
class RelationalConnectorDialectTest {

  @Test
  @DisplayName("PostgreSQL 连接器拼出标准 URL 并声明读写事务能力")
  void postgresqlDialect() {
    PostgresqlConnector connector =
        new PostgresqlConnector("db.internal", 5432, "sales", "app", "secret");

    assertThat(connector.getType()).isEqualTo("postgresql");
    assertThat(connector.jdbcUrl()).isEqualTo("jdbc:postgresql://db.internal:5432/sales");
    assertThat(connector.getCapabilities().supportsWrite()).isTrue();
    assertThat(connector.getCapabilities().supportsTransaction()).isTrue();
  }

  @Test
  @DisplayName("MySQL 连接器拼出标准 URL，并显式打开时区与时间戳处理")
  void mysqlDialect() {
    MysqlConnector connector = new MysqlConnector("db.internal", 3306, "sales", "app", "secret");

    assertThat(connector.getType()).isEqualTo("mysql");
    assertThat(connector.jdbcUrl())
        .startsWith("jdbc:mysql://db.internal:3306/sales")
        .contains("serverTimezone=Asia/Shanghai")
        .contains("zeroDateTimeBehavior=CONVERT_TO_NULL");
    assertThat(connector.getCapabilities().supportsWrite()).isTrue();
  }

  @Test
  @DisplayName("端口可省略，使用各自默认端口")
  void defaultPorts() {
    assertThat(new PostgresqlConnector("host", 0, "db", "u", "p").jdbcUrl())
        .isEqualTo("jdbc:postgresql://host:5432/db");
    assertThat(new MysqlConnector("host", 0, "db", "u", "p").jdbcUrl())
        .startsWith("jdbc:mysql://host:3306/db");
  }

  @Test
  @DisplayName("无法连通时 testConnection 返回失败而不是抛异常")
  void unreachableDatabaseIsReported() {
    PostgresqlConnector connector =
        new PostgresqlConnector("127.0.0.1", 1, "nonexistent", "nobody", "wrong");

    ConnectionTestResult result = connector.testConnection();

    assertThat(result.success()).isFalse();
    assertThat(result.reason()).isNotBlank();
  }
}
