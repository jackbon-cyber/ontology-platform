package com.example.border.platform.integration.connector;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 基于 JDBC 的连接器通用实现。
 *
 * <p>PostgreSQL / MySQL / H2 等关系型数据源的差异只在 URL 拼装与少量方言上，
 * 主干逻辑（连接管理、元数据发现、读数据、执行查询）放在这里，
 * 子类只覆盖方言。这样新增一种关系型数据源不必复制几百行 JDBC 样板。
 *
 * <p><b>为什么用 {@link Supplier} 而不是直接存 URL</b>：连接串里可能含口令，
 * 延迟到使用时才拼装，避免口令被提前固化在对象字段里被日志打出。
 */
public abstract class JdbcConnector implements OntologyConnector {

  /** 命名参数占位符，如 {@code :id}。 */
  private static final Pattern NAMED_PARAMETER = Pattern.compile(":([A-Za-z_][A-Za-z0-9_]*)");

  /** 未连接时的默认原因。 */
  private static final String NOT_CONNECTED = "未建立连接";

  private final String type;
  private final Supplier<String> jdbcUrlSupplier;
  private final String username;
  private final String password;

  private Connection connection;

  protected JdbcConnector(
      String type, Supplier<String> jdbcUrlSupplier, String username, String password) {
    this.type = type;
    this.jdbcUrlSupplier = jdbcUrlSupplier;
    this.username = username;
    this.password = password;
  }

  @Override
  public void connect() {
    if (connection != null) {
      return;
    }
    String url = jdbcUrlSupplier.get();
    try {
      connection = username == null
          ? DriverManager.getConnection(url)
          : DriverManager.getConnection(url, username, password);
    } catch (SQLException e) {
      throw new ConnectorException("连接数据源失败: " + url + " —— " + e.getMessage(), e);
    }
  }

  @Override
  public void disconnect() {
    if (connection == null) {
      return;
    }
    try {
      connection.close();
    } catch (SQLException e) {
      // 关闭失败不影响「已断开」的结论，但要把原因留下，不能静默吞掉。
      throw new ConnectorException("关闭连接失败: " + e.getMessage(), e);
    } finally {
      connection = null;
    }
  }

  @Override
  public ConnectionTestResult testConnection() {
    String url = jdbcUrlSupplier.get();
    try (Connection probe = username == null
        ? DriverManager.getConnection(url)
        : DriverManager.getConnection(url, username, password)) {
      return ConnectionTestResult.ok(type, probe.getMetaData().getDatabaseProductVersion());
    } catch (SQLException e) {
      return ConnectionTestResult.failure(type, describe(url, e));
    }
  }

  /**
   * 把 JDBC 异常翻译成可操作的中文原因。
   *
   * <p>原始 SQLException 的 message 常常只有一句英文和 SQLState，
   * 运维看到「Connection refused」并不能立刻判断是网络、鉴权还是库名写错。
   */
  private String describe(String url, SQLException e) {
    String sqlState = e.getSQLState() == null ? "" : e.getSQLState();
    String hint;
    if (sqlState.startsWith("08") || sqlState.startsWith("28") || sqlState.isEmpty()) {
      hint = "（可能原因：网络不可达、端口错误、鉴权失败或数据库不存在）";
    } else if (sqlState.startsWith("3D")) {
      hint = "（数据库不存在，请检查库名）";
    } else if (sqlState.startsWith("42")) {
      hint = "（对象或权限不存在）";
    } else {
      hint = "";
    }
    return "无法连接 " + url + hint + "：" + e.getMessage();
  }

  @Override
  public List<String> discoverSchemas() {
    Connection conn = requireConnection();
    try {
      List<String> schemas = new ArrayList<>();
      try (ResultSet catalogs = conn.getMetaData().getCatalogs()) {
        while (catalogs.next()) {
          schemas.add(catalogs.getString(1));
        }
      }
      if (schemas.isEmpty()) {
        // 部分数据库（如 H2 内存库的部分模式）不暴露 catalog，退回 schema 维度。
        try (ResultSet result = conn.getMetaData().getSchemas()) {
          while (result.next()) {
            schemas.add(result.getString("TABLE_SCHEM"));
          }
        }
      }
      return schemas;
    } catch (SQLException e) {
      throw new ConnectorException("发现 schema 失败: " + e.getMessage(), e);
    }
  }

  @Override
  public SchemaDescriptor getSchema(String schema) {
    Connection conn = requireConnection();
    Set<String> primaryKeys = new LinkedHashSet<>();
    List<TableDescriptor> tables = new ArrayList<>();
    try {
      DatabaseMetaData metaData = conn.getMetaData();
      try (ResultSet rs = metaData.getTables(schema, null, "%", new String[] {"TABLE"})) {
        while (rs.next()) {
          String tableName = rs.getString("TABLE_NAME");
          tables.add(new TableDescriptor(tableName, readColumns(metaData, schema, tableName)));
          primaryKeys.addAll(readPrimaryKeys(metaData, schema, tableName));
        }
      }
      // 主键信息来自另一个元数据视图，读完再回填，避免每条列查询都开一次结果集。
      List<TableDescriptor> withKeys = new ArrayList<>();
      for (TableDescriptor table : tables) {
        List<ColumnDescriptor> columns = table.columns().stream()
            .map(column -> primaryKeys.contains(table.name() + "." + column.name())
                ? new ColumnDescriptor(column.name(), column.jdbcType(), column.typeName(),
                    column.nullable(), true)
                : column)
            .toList();
        withKeys.add(new TableDescriptor(table.name(), columns));
      }
      return new SchemaDescriptor(schema, withKeys);
    } catch (SQLException e) {
      throw new ConnectorException("读取 schema 结构失败: " + e.getMessage(), e);
    }
  }

  private List<ColumnDescriptor> readColumns(
      DatabaseMetaData metaData, String schema, String tableName) throws SQLException {
    List<ColumnDescriptor> columns = new ArrayList<>();
    try (ResultSet rs = metaData.getColumns(schema, null, tableName, "%")) {
      while (rs.next()) {
        columns.add(new ColumnDescriptor(
            rs.getString("COLUMN_NAME"),
            rs.getInt("DATA_TYPE"),
            rs.getString("TYPE_NAME"),
            rs.getInt("NULLABLE") == DatabaseMetaData.columnNullable,
            false));
      }
    }
    return columns;
  }

  private Set<String> readPrimaryKeys(
      DatabaseMetaData metaData, String schema, String tableName) throws SQLException {
    Set<String> keys = new LinkedHashSet<>();
    try (ResultSet rs = metaData.getPrimaryKeys(schema, null, tableName)) {
      while (rs.next()) {
        keys.add(tableName + "." + rs.getString("COLUMN_NAME"));
      }
    }
    return keys;
  }

  @Override
  public List<Map<String, Object>> readData(ReadRequest request) {
    String columns = request.columns().isEmpty()
        ? "*"
        : String.join(", ", request.columns());
    String sql = "SELECT " + columns + " FROM " + request.table()
        + " LIMIT " + request.limit() + " OFFSET " + request.offset();
    return executeQuery(sql, Map.of()).rows();
  }

  @Override
  public QueryResult executeQuery(String query, Map<String, Object> parameters) {
    Connection conn = requireConnection();
    PreparedStatementSpec spec = prepare(query, parameters);
    try (PreparedStatement statement = conn.prepareStatement(spec.sql())) {
      for (int i = 0; i < spec.values().size(); i++) {
        statement.setObject(i + 1, spec.values().get(i));
      }
      boolean hasResultSet = statement.execute();
      if (!hasResultSet) {
        return QueryResult.empty();
      }
      try (ResultSet rs = statement.getResultSet()) {
        ResultSetMetaData meta = rs.getMetaData();
        int columnCount = meta.getColumnCount();
        List<String> columns = new ArrayList<>(columnCount);
        for (int i = 1; i <= columnCount; i++) {
          columns.add(meta.getColumnLabel(i));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs.next()) {
          Map<String, Object> row = new LinkedHashMap<>();
          for (int i = 1; i <= columnCount; i++) {
            row.put(columns.get(i - 1), rs.getObject(i));
          }
          rows.add(row);
        }
        return new QueryResult(columns, rows);
      }
    } catch (SQLException e) {
      throw new ConnectorException("执行查询失败: " + e.getMessage(), e);
    }
  }

  /**
   * 把 {@code :name} 命名参数改写成 JDBC 的 {@code ?} 占位符。
   *
   * <p>为什么不直接用字符串拼接：参数值来自外部输入，拼接即可注入。
   */
  private PreparedStatementSpec prepare(String query, Map<String, Object> parameters) {
    Map<String, Object> safeParameters = parameters == null ? Map.of() : parameters;
    Matcher matcher = NAMED_PARAMETER.matcher(query);
    StringBuilder sql = new StringBuilder();
    List<Object> values = new ArrayList<>();
    while (matcher.find()) {
      String name = matcher.group(1);
      if (!safeParameters.containsKey(name)) {
        throw new IllegalArgumentException("缺少命名参数取值: " + name);
      }
      values.add(safeParameters.get(name));
      matcher.appendReplacement(sql, "?");
    }
    matcher.appendTail(sql);
    return new PreparedStatementSpec(sql.toString(), values);
  }

  @Override
  public HealthStatus getHealthStatus() {
    if (connection == null) {
      return HealthStatus.unavailable(NOT_CONNECTED);
    }
    try {
      if (connection.isClosed()) {
        return HealthStatus.unavailable("连接已关闭");
      }
      try (Statement statement = connection.createStatement()) {
        statement.execute("SELECT 1");
      }
      return HealthStatus.healthy();
    } catch (SQLException e) {
      return HealthStatus.unavailable("连接不可用: " + e.getMessage());
    }
  }

  @Override
  public String getType() {
    return type;
  }

  /**
   * 取当前连接，未连接时报错。
   *
   * <p>不自动连接：静默重连会掩盖「忘了 connect」这类调用顺序问题。
   */
  protected Connection requireConnection() {
    if (connection == null) {
      throw new ConnectorException("连接器尚未连接，请先调用 connect()");
    }
    return connection;
  }

  /** 已改写的 SQL 与按顺序排列的参数值。 */
  private record PreparedStatementSpec(String sql, List<Object> values) {
  }
}
