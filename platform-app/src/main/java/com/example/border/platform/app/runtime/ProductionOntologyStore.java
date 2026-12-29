package com.example.border.platform.app.runtime;

import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 订单异常场景的 JDBC 真实实例仓储。
 *
 * <p>为什么用独立 JDBC 仓储而不是扩展内存 {@code ObjectInstanceStore}：内存实现是
 * 平台既有组件契约，直接改写会破坏大量既有单元测试；本仓储承担生产路径的真实持久化，
 * 在 {@code platform-app} 装配层与内存实现隔离选择。
 *
 * <p>对象属性以 JSON 文本落库，保证新增可选属性无需迁移表结构，同时业务主键
 * （tenant + object_type + business_key）唯一约束保证重复导入幂等。
 */
public final class ProductionOntologyStore implements AutoCloseable {

  /** 表前缀常量，避免魔法值散落。 */
  public static final String TABLE_OBJECTS = "oe_object_instance";

  /** 关系表名常量。 */
  public static final String TABLE_RELATIONSHIPS = "oe_relationship_instance";

  private static final String CREATE_OBJECTS_SQL = "CREATE TABLE IF NOT EXISTS " + TABLE_OBJECTS + " ("
      + "tenant VARCHAR(64) NOT NULL, "
      + "workspace VARCHAR(64) NOT NULL, "
      + "id VARCHAR(128) NOT NULL, "
      + "object_type VARCHAR(128) NOT NULL, "
      + "business_key VARCHAR(256) NOT NULL, "
      + "version INT NOT NULL, "
      + "properties_json CLOB NOT NULL, "
      + "PRIMARY KEY (tenant, workspace, id), "
      + "UNIQUE (tenant, workspace, object_type, business_key))";

  private static final String CREATE_RELATIONSHIPS_SQL = "CREATE TABLE IF NOT EXISTS "
      + TABLE_RELATIONSHIPS + " ("
      + "tenant VARCHAR(64) NOT NULL, "
      + "workspace VARCHAR(64) NOT NULL, "
      + "id VARCHAR(128) NOT NULL, "
      + "relationship_type VARCHAR(128) NOT NULL, "
      + "from_object_id VARCHAR(128) NOT NULL, "
      + "from_object_type VARCHAR(128) NOT NULL, "
      + "to_object_id VARCHAR(128) NOT NULL, "
      + "to_object_type VARCHAR(128) NOT NULL, "
      + "PRIMARY KEY (tenant, workspace, id), "
      + "UNIQUE (tenant, workspace, relationship_type, from_object_id, to_object_id))";

  private final String jdbcUrl;
  private final String user;
  private final String password;
  private final Connection connection;

  /**
   * 建立 JDBC 连接并初始化表结构。
   *
   * @param jdbcUrl JDBC URL
   * @param user 数据库用户
   * @param password 数据库口令
   */
  public ProductionOntologyStore(String jdbcUrl, String user, String password) {
    this.jdbcUrl = jdbcUrl;
    this.user = user;
    this.password = password;
    try {
      this.connection = DriverManager.getConnection(jdbcUrl, user, password);
      try (Statement statement = connection.createStatement()) {
        statement.execute(CREATE_OBJECTS_SQL);
        statement.execute(CREATE_RELATIONSHIPS_SQL);
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("初始化订单异常实例表失败", exception);
    }
  }

  /**
   * 幂等保存对象实例：相同业务键重复导入返回既有实例，不产生重复记录。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param businessKey 外部业务键
   * @param instance 对象实例
   * @return 落库后的实例
   */
  public ObjectInstance saveObject(
      String tenant, String workspace, String businessKey, ObjectInstance instance) {
    String sql = "MERGE INTO " + TABLE_OBJECTS + " KEY (tenant, workspace, object_type, business_key) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?)";
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, instance.id());
      statement.setString(4, instance.objectType());
      statement.setString(5, businessKey);
      statement.setInt(6, instance.version());
      statement.setString(7, JsonCodec.write(instance.properties()));
      statement.executeUpdate();
      return findByBusinessKey(tenant, workspace, instance.objectType(), businessKey)
          .orElseThrow(() -> new IllegalStateException("对象实例写入后无法回读: " + businessKey));
    } catch (SQLException exception) {
      throw new IllegalStateException("保存对象实例失败: " + businessKey, exception);
    }
  }

  /**
   * 按租户、工作空间与对象 id 查询实例。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param id 实例 id
   * @return 实例，不存在为空
   */
  public Optional<ObjectInstance> findObject(String tenant, String workspace, String id) {
    String sql = "SELECT id, object_type, version, properties_json FROM " + TABLE_OBJECTS
        + " WHERE tenant = ? AND workspace = ? AND id = ?";
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, id);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() ? Optional.of(readObject(result)) : Optional.empty();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("查询对象实例失败: " + id, exception);
    }
  }

  /**
   * 按业务键查询实例。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param objectType 对象类型
   * @param businessKey 外部业务键
   * @return 实例，不存在为空
   */
  public Optional<ObjectInstance> findByBusinessKey(
      String tenant, String workspace, String objectType, String businessKey) {
    String sql = "SELECT id, object_type, version, properties_json FROM " + TABLE_OBJECTS
        + " WHERE tenant = ? AND workspace = ? AND object_type = ? AND business_key = ?";
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, objectType);
      statement.setString(4, businessKey);
      try (ResultSet result = statement.executeQuery()) {
        return result.next() ? Optional.of(readObject(result)) : Optional.empty();
      }
    } catch (SQLException exception) {
      throw new IllegalStateException("按业务键查询对象实例失败: " + businessKey, exception);
    }
  }

  /**
   * 按对象类型列出实例。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param objectType 对象类型
   * @return 实例列表
   */
  public List<ObjectInstance> listByType(String tenant, String workspace, String objectType) {
    String sql = "SELECT id, object_type, version, properties_json FROM " + TABLE_OBJECTS
        + " WHERE tenant = ? AND workspace = ? AND object_type = ? ORDER BY id";
    List<ObjectInstance> instances = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, objectType);
      try (ResultSet result = statement.executeQuery()) {
        while (result.next()) {
          instances.add(readObject(result));
        }
      }
      return instances;
    } catch (SQLException exception) {
      throw new IllegalStateException("按类型列出对象实例失败: " + objectType, exception);
    }
  }

  /**
   * 幂等保存关系实例。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param relationship 关系实例
   */
  public void saveRelationship(String tenant, String workspace, RelationshipInstance relationship) {
    String sql = "MERGE INTO " + TABLE_RELATIONSHIPS
        + " KEY (tenant, workspace, relationship_type, from_object_id, to_object_id) "
        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, relationship.id());
      statement.setString(4, relationship.relationshipType());
      statement.setString(5, relationship.fromObjectId());
      statement.setString(6, relationship.fromObjectType());
      statement.setString(7, relationship.toObjectId());
      statement.setString(8, relationship.toObjectType());
      statement.executeUpdate();
    } catch (SQLException exception) {
      throw new IllegalStateException("保存关系实例失败: " + relationship.id(), exception);
    }
  }

  /**
   * 查询从指定对象出发的关系。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param fromObjectId 起点对象 id
   * @return 关系列表
   */
  public List<RelationshipInstance> findRelationshipsFrom(
      String tenant, String workspace, String fromObjectId) {
    String sql = "SELECT id, relationship_type, from_object_id, from_object_type, "
        + "to_object_id, to_object_type FROM " + TABLE_RELATIONSHIPS
        + " WHERE tenant = ? AND workspace = ? AND from_object_id = ? ORDER BY id";
    List<RelationshipInstance> relationships = new ArrayList<>();
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, workspace);
      statement.setString(3, fromObjectId);
      try (ResultSet result = statement.executeQuery()) {
        while (result.next()) {
          relationships.add(new RelationshipInstance(
              result.getString("id"),
              result.getString("relationship_type"),
              result.getString("from_object_id"),
              result.getString("from_object_type"),
              result.getString("to_object_id"),
              result.getString("to_object_type")));
        }
      }
      return relationships;
    } catch (SQLException exception) {
      throw new IllegalStateException("查询关系实例失败: " + fromObjectId, exception);
    }
  }

  /**
   * 按业务属性等值条件查询实例。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param objectType 对象类型
   * @param conditions 属性等值条件
   * @return 命中的实例列表
   */
  public List<ObjectInstance> queryByProperties(
      String tenant, String workspace, String objectType, Map<String, Object> conditions) {
    List<ObjectInstance> matches = new ArrayList<>();
    for (ObjectInstance candidate : listByType(tenant, workspace, objectType)) {
      boolean allMatched = true;
      for (Map.Entry<String, Object> condition : conditions.entrySet()) {
        if (!String.valueOf(condition.getValue())
            .equals(String.valueOf(candidate.get(condition.getKey())))) {
          allMatched = false;
          break;
        }
      }
      if (allMatched) {
        matches.add(candidate);
      }
    }
    return matches;
  }

  /** 关闭底层 JDBC 连接。 */
  @Override
  public void close() {
    try {
      connection.close();
    } catch (SQLException exception) {
      throw new IllegalStateException("关闭订单异常实例连接失败", exception);
    }
  }

  /** 打开同库独立 JDBC 连接，供幂等门等组件使用。 */
  public java.sql.Connection openConnection() throws java.sql.SQLException {
    return DriverManager.getConnection(jdbcUrl, user, password);
  }

  /** 返回 JDBC URL，供重启验证复用同一数据库。 */
  public String jdbcUrl() {
    return jdbcUrl;
  }

  /** 返回数据库用户，供同库独立连接复用。 */
  public String user() {
    return user;
  }

  /** 返回数据库口令，供同库独立连接复用。 */
  public String password() {
    return password;
  }

  private static ObjectInstance readObject(ResultSet result) throws SQLException {
    Map<String, Object> properties = JsonCodec.read(result.getString("properties_json"));
    return new ObjectInstance(
        result.getString("id"),
        result.getString("object_type"),
        new LinkedHashMap<>(properties),
        result.getInt("version"));
  }
}
