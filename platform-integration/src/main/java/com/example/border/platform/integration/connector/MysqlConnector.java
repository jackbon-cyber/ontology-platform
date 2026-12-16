package com.example.border.platform.integration.connector;

/**
 * MySQL 连接器。
 *
 * <p>URL 上显式带上时区与「零日期转 null」两个参数：
 * 前者避免服务器时区与本机不一致导致时间字段偏移，
 * 后者避免 {@code 0000-00-00} 这类历史脏数据在读取时直接抛异常。
 */
public class MysqlConnector extends JdbcConnector {

  public static final String TYPE = "mysql";

  /** 默认端口。 */
  public static final int DEFAULT_PORT = 3306;

  /** 连接参数：时区与零日期处理。 */
  private static final String PARAMETERS =
      "?useUnicode=true&characterEncoding=UTF-8"
          + "&serverTimezone=Asia/Shanghai"
          + "&zeroDateTimeBehavior=CONVERT_TO_NULL"
          + "&useSSL=false&allowPublicKeyRetrieval=true";

  private final String url;

  public MysqlConnector(
      String host, int port, String database, String username, String password) {
    super(TYPE, () -> buildUrl(host, port, database), username, password);
    this.url = buildUrl(host, port, database);
  }

  /** 拼装 JDBC URL。 */
  public static String buildUrl(String host, int port, String database) {
    int effectivePort = port <= 0 ? DEFAULT_PORT : port;
    return "jdbc:mysql://" + host + ":" + effectivePort + "/" + database + PARAMETERS;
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
