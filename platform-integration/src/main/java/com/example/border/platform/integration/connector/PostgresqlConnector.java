package com.example.border.platform.integration.connector;

/**
 * PostgreSQL 连接器。
 *
 * <p>PostgreSQL 的能力最完整（读写、事务、分页下推），因此直接声明 full。
 */
public class PostgresqlConnector extends JdbcConnector {

  public static final String TYPE = "postgresql";

  /** 默认端口。 */
  public static final int DEFAULT_PORT = 5432;

  private final String url;

  public PostgresqlConnector(
      String host, int port, String database, String username, String password) {
    super(TYPE, () -> buildUrl(host, port, database), username, password);
    this.url = buildUrl(host, port, database);
  }

  /** 拼装 JDBC URL。 */
  public static String buildUrl(String host, int port, String database) {
    int effectivePort = port <= 0 ? DEFAULT_PORT : port;
    return "jdbc:postgresql://" + host + ":" + effectivePort + "/" + database;
  }

  /** 当前使用的 JDBC URL（不含口令）。 */
  public String jdbcUrl() {
    return url;
  }

  @Override
  public ConnectorCapabilities getCapabilities() {
    return ConnectorCapabilities.full();
  }
}
