package com.example.border.platform.app.security;

import com.example.border.platform.action.ActionRequest;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * 持久化幂等门。
 *
 * <p>与内存 {@code IdempotencyGate} 保持同一语义：同键同请求体只生效一次，
 * 同键不同请求体直接拒绝；结果落 JDBC 表后即使重启也不会重复执行。
 */
public final class PersistentIdempotencyGate {

  private static final String TABLE_IDEMPOTENCY = "oe_idempotency_record";
  private static final String CREATE_SQL = "CREATE TABLE IF NOT EXISTS " + TABLE_IDEMPOTENCY + " ("
      + "tenant VARCHAR(64) NOT NULL, "
      + "idempotency_key VARCHAR(256) NOT NULL, "
      + "action_id VARCHAR(128) NOT NULL, "
      + "request_fingerprint VARCHAR(512) NOT NULL, "
      + "status VARCHAR(32) NOT NULL, "
      + "PRIMARY KEY (tenant, idempotency_key))";

  private final com.example.border.platform.app.runtime.ProductionOntologyStore store;
  private final String tenant;

  /**
   * 构造幂等门并初始化表结构。
   *
   * @param store 生产实例仓储
   * @param tenant 租户
   */
  public PersistentIdempotencyGate(
      com.example.border.platform.app.runtime.ProductionOntologyStore store, String tenant) {
    this.store = store;
    this.tenant = tenant;
    try (java.sql.Connection connection = store.openConnection();
        java.sql.Statement statement = connection.createStatement()) {
      statement.execute(CREATE_SQL);
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException("初始化幂等记录表失败", exception);
    }
  }

  /**
   * 认领幂等键。
   *
   * @param request 动作请求
   * @return true 表示首次认领；false 表示重复提交
   */
  public boolean claim(ActionRequest request) {
    String key = request.idempotencyKey();
    String fingerprint = fingerprint(request);
    Optional<Record> existing = find(key);
    if (existing.isPresent()) {
      if (!Objects.equals(existing.get().fingerprint(), fingerprint)) {
        throw new IllegalStateException("幂等键 " + key + " 已用于不同的请求体");
      }
      return false;
    }
    insert(key, request.actionId(), fingerprint);
    return true;
  }

  /** 标记幂等记录执行成功。 */
  public void markSucceeded(String key) {
    updateStatus(key, "SUCCEEDED");
  }

  /** 标记幂等记录验证失败，允许人工介入或补偿后重试。 */
  public void markFailed(String key) {
    updateStatus(key, "VERIFICATION_FAILED");
  }

  /** 查询幂等记录状态。 */
  public Optional<String> statusOf(String key) {
    return find(key).map(Record::status);
  }

  private String fingerprint(ActionRequest request) {
    Map<String, Object> sorted = new java.util.TreeMap<>(request.params());
    return request.actionId() + "|" + sorted;
  }

  private Optional<Record> find(String key) {
    String sql = "SELECT action_id, request_fingerprint, status FROM " + TABLE_IDEMPOTENCY
        + " WHERE tenant = ? AND idempotency_key = ?";
    try (java.sql.Connection connection = store.openConnection();
        java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, key);
      try (java.sql.ResultSet result = statement.executeQuery()) {
        return result.next() ? Optional.of(new Record(
            result.getString("action_id"),
            result.getString("request_fingerprint"),
            result.getString("status"))) : Optional.empty();
      }
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException("查询幂等记录失败: " + key, exception);
    }
  }

  private void insert(String key, String actionId, String fingerprint) {
    String sql = "INSERT INTO " + TABLE_IDEMPOTENCY
        + " (tenant, idempotency_key, action_id, request_fingerprint, status) VALUES (?, ?, ?, ?, ?)";
    try (java.sql.Connection connection = store.openConnection();
        java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, tenant);
      statement.setString(2, key);
      statement.setString(3, actionId);
      statement.setString(4, fingerprint);
      statement.setString(5, "PENDING");
      statement.executeUpdate();
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException("写入幂等记录失败: " + key, exception);
    }
  }

  private void updateStatus(String key, String status) {
    String sql = "UPDATE " + TABLE_IDEMPOTENCY + " SET status = ?"
        + " WHERE tenant = ? AND idempotency_key = ?";
    try (java.sql.Connection connection = store.openConnection();
        java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, status);
      statement.setString(2, tenant);
      statement.setString(3, key);
      statement.executeUpdate();
    } catch (java.sql.SQLException exception) {
      throw new IllegalStateException("更新幂等记录失败: " + key, exception);
    }
  }

  private record Record(String actionId, String fingerprint, String status) {
  }
}
