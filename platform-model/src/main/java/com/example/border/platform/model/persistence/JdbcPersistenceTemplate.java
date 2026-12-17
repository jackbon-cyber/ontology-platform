package com.example.border.platform.model.persistence;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * 基于 JDBC 的仓储模板。
 *
 * <p>为什么抽这一层：Studio 的四类实体（关系类型、关系实例、事件定义、事件发布）
 * 的读写代码结构完全一样，只有 SQL 与行映射不同。把「连接→预编译→执行→映射→关闭」
 * 收敛到一处，实体仓储只写 SQL 和映射，不必各自重复资源管理。
 *
 * <p>租户隔离是硬约束：每次操作先设置 {@code app.tenant_id}，
 * 与 001/002 迁移中的 RLS 策略配合，即使 SQL 写漏了 WHERE 也不会跨租户。
 *
 * @param <T> 实体类型
 */
public abstract class JdbcPersistenceTemplate<T> {

  private final ConnectionProvider connections;
  private final String tenantId;

  protected JdbcPersistenceTemplate(ConnectionProvider connections, String tenantId) {
    this.connections = Objects.requireNonNull(connections, "connections");
    this.tenantId = Objects.requireNonNull(tenantId, "tenantId");
  }

  /** 当前租户。 */
  protected String tenantId() {
    return tenantId;
  }

  /**
   * 在已设置租户上下文的连接上执行一段工作。
   *
   * <p>连接自动提交：单条语句失败即回滚，不需要调用方处理事务边界。
   *
   * @param work 使用连接的工作
   * @param <R>  返回类型
   * @return 工作结果
   */
  protected <R> R withConnection(Function<Connection, R> work) {
    try (Connection connection = connections.get()) {
      // SET LOCAL 的作用域是当前事务；自动提交下等价于当前语句。
      try (var statement = connection.prepareStatement(
          "SELECT set_config('app.tenant_id', ?, false)")) {
        statement.setString(1, tenantId);
        statement.execute();
      }
      return work.apply(connection);
    } catch (SQLException exception) {
      throw new PersistenceException("数据库操作失败: " + exception.getMessage(), exception);
    }
  }

  /** 查询多行。 */
  protected <R> List<R> query(String sql, RowMapper<R> mapper, Object... parameters) {
    return withConnection(connection -> {
      try (var statement = connection.prepareStatement(sql)) {
        bind(statement, parameters);
        try (var resultSet = statement.executeQuery()) {
          List<R> rows = new java.util.ArrayList<>();
          while (resultSet.next()) {
            rows.add(mapper.map(resultSet));
          }
          return rows;
        }
      } catch (SQLException exception) {
        throw new PersistenceException("查询失败: " + exception.getMessage(), exception);
      }
    });
  }

  /** 查询单行。 */
  protected <R> Optional<R> queryOne(String sql, RowMapper<R> mapper, Object... parameters) {
    List<R> rows = query(sql, mapper, parameters);
    return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
  }

  /** 执行写语句，返回影响行数。 */
  protected int update(String sql, Object... parameters) {
    return withConnection(connection -> {
      try (var statement = connection.prepareStatement(sql)) {
        bind(statement, parameters);
        return statement.executeUpdate();
      } catch (SQLException exception) {
        throw new PersistenceException("写入失败: " + exception.getMessage(), exception);
      }
    });
  }

  private static void bind(java.sql.PreparedStatement statement, Object... parameters)
      throws SQLException {
    for (int index = 0; index < parameters.length; index++) {
      statement.setObject(index + 1, parameters[index]);
    }
  }

  /** 行映射。 */
  @FunctionalInterface
  public interface RowMapper<R> {
    R map(java.sql.ResultSet resultSet) throws SQLException;
  }
}
