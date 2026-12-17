package com.example.border.platform.model.relationship;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.example.border.platform.model.persistence.ConnectionProvider;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;

/**
 * JDBC 实现跑同一套契约（5.5 验收）。
 *
 * <p>需要真实 PostgreSQL：设置环境变量 {@code ONTOLOGY_PG_URL}
 * （如 {@code jdbc:postgresql://127.0.0.1:55432/ontology}）、
 * {@code ONTOLOGY_PG_USER}、{@code ONTOLOGY_PG_PASSWORD}。
 * 未设置时跳过而不是失败：默认构建不应依赖数据库。
 *
 * <p>每个测试类用独立租户与 Workspace，避免并行执行时互相污染。
 */
class JdbcRelationshipTypeRepositoryIT extends RelationshipTypeRepositoryContract {

  private static final String TENANT_ID = UUID.randomUUID().toString();
  private static final String WORKSPACE = "ws-jdbc-" + UUID.randomUUID();

  private static ConnectionProvider connections;

  /** 仅在配置了数据库时才执行。 */
  private static boolean available() {
    return System.getenv("ONTOLOGY_PG_URL") != null;
  }

  @BeforeAll
  static void prepareDatabase() throws SQLException {
    assumeTrue(available(), "未配置 ONTOLOGY_PG_URL，跳过真实数据库契约测试");
    String url = System.getenv("ONTOLOGY_PG_URL");
    String user = System.getenv().getOrDefault("ONTOLOGY_PG_USER", "postgres");
    String password = System.getenv().getOrDefault("ONTOLOGY_PG_PASSWORD", "postgres");
    connections = () -> DriverManager.getConnection(url, user, password);
    try (Connection connection = connections.get(); Statement statement = connection.createStatement()) {
      statement.execute(
          "INSERT INTO tenant (id, name, enabled) VALUES ('" + TENANT_ID + "', 'jdbc-" + TENANT_ID
              + "', TRUE) ON CONFLICT (name) DO NOTHING");
      statement.execute(
          "INSERT INTO workspace (id, tenant_id) VALUES ('" + WORKSPACE + "', '" + TENANT_ID
              + "') ON CONFLICT (id) DO UPDATE SET tenant_id = EXCLUDED.tenant_id");
    }
  }

  @AfterAll
  static void cleanUp() throws SQLException {
    if (connections == null) {
      return;
    }
    try (Connection connection = connections.get(); Statement statement = connection.createStatement()) {
      statement.execute("SET app.tenant_id = '" + TENANT_ID + "'");
      statement.execute("DELETE FROM relationship_type WHERE workspace_id = '" + WORKSPACE + "'");
    }
  }

  @Override
  protected RelationshipTypeRepository repository() {
    // 每个用例前清空本 Workspace，保证用例之间互不影响。
    try (Connection connection = connections.get(); Statement statement = connection.createStatement()) {
      statement.execute("SET app.tenant_id = '" + TENANT_ID + "'");
      statement.execute("DELETE FROM relationship_type WHERE workspace_id = '" + WORKSPACE + "'");
    } catch (SQLException exception) {
      throw new IllegalStateException("清理测试数据失败", exception);
    }
    return new JdbcRelationshipTypeRepository(connections, TENANT_ID, WORKSPACE);
  }
}
