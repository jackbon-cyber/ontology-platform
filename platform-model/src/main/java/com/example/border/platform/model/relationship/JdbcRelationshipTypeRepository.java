package com.example.border.platform.model.relationship;

import com.example.border.platform.model.persistence.ConnectionProvider;
import com.example.border.platform.model.persistence.JdbcPersistenceTemplate;
import java.util.List;
import java.util.Optional;

/**
 * 关系类型的 JDBC 实现（表见 002_studio_entities.sql）。
 *
 * <p>与 {@link RelationshipTypeStore} 实现同一契约 {@link RelationshipTypeRepository}，
 * 通过同一套测试验证行为一致。唯一约束冲突在这里转换成与内存实现相同的
 * {@link IllegalStateException}，调用方（HTTP 层）无需区分底层实现。
 */
public class JdbcRelationshipTypeRepository
    extends JdbcPersistenceTemplate<RelationshipType>
    implements RelationshipTypeRepository {

  private static final String INSERT_SQL =
      "INSERT INTO relationship_type (id, workspace_id, tenant_id, source_object_type,"
          + " target_object_type, cardinality, reverse_name) VALUES (?, ?, ?::uuid, ?, ?, ?, ?)"
          + " ON CONFLICT (tenant_id, workspace_id, id) DO UPDATE SET"
          + " source_object_type = EXCLUDED.source_object_type,"
          + " target_object_type = EXCLUDED.target_object_type,"
          + " cardinality = EXCLUDED.cardinality,"
          + " reverse_name = EXCLUDED.reverse_name";

  private static final String SELECT_SQL =
      "SELECT id, source_object_type, target_object_type, cardinality, reverse_name"
          + " FROM relationship_type WHERE tenant_id = ?::uuid AND workspace_id = ?";

  private final String workspaceId;

  public JdbcRelationshipTypeRepository(
      ConnectionProvider connections, String tenantId, String workspaceId) {
    super(connections, tenantId);
    if (workspaceId == null || workspaceId.isBlank()) {
      throw new IllegalArgumentException("Workspace 不能为空");
    }
    this.workspaceId = workspaceId;
  }

  @Override
  public void save(RelationshipType type) {
    try {
      update(INSERT_SQL, type.id(), workspaceId, tenantId(),
          type.sourceObjectType(), type.targetObjectType(),
          type.cardinality().name(), type.reverseName());
    } catch (com.example.border.platform.model.persistence.PersistenceException exception) {
      // 唯一约束 = 反向名冲突，映射成与内存实现一致的异常类型。
      if (exception.getMessage() != null && exception.getMessage().contains("relationship_type_reverse_uk")) {
        throw new IllegalStateException(
            "反向关系名已被占用: " + type.sourceObjectType() + "." + type.reverseName());
      }
      throw exception;
    }
  }

  @Override
  public Optional<RelationshipType> find(String id) {
    return queryOne(SELECT_SQL + " AND id = ?", JdbcRelationshipTypeRepository::mapRow,
        tenantId(), workspaceId, id);
  }

  @Override
  public List<RelationshipType> all() {
    return query(SELECT_SQL + " ORDER BY id", JdbcRelationshipTypeRepository::mapRow,
        tenantId(), workspaceId);
  }

  @Override
  public boolean delete(String id) {
    return update("DELETE FROM relationship_type"
        + " WHERE tenant_id = ?::uuid AND workspace_id = ? AND id = ?",
        tenantId(), workspaceId, id) > 0;
  }

  private static RelationshipType mapRow(java.sql.ResultSet resultSet) throws java.sql.SQLException {
    return new RelationshipType(
        resultSet.getString("id"),
        resultSet.getString("source_object_type"),
        resultSet.getString("target_object_type"),
        Cardinality.parse(resultSet.getString("cardinality")),
        resultSet.getString("reverse_name"));
  }
}
