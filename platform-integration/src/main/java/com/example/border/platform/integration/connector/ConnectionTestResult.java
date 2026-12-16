package com.example.border.platform.integration.connector;

/**
 * 连通性测试结果。
 *
 * @param success         是否可用
 * @param connectorType   连接器类型
 * @param databaseVersion 数据库版本；失败时为 null
 * @param reason          失败原因；成功时为 null
 */
public record ConnectionTestResult(
    boolean success, String connectorType, String databaseVersion, String reason) {

  public static ConnectionTestResult ok(String connectorType, String databaseVersion) {
    return new ConnectionTestResult(true, connectorType, databaseVersion, null);
  }

  public static ConnectionTestResult failure(String connectorType, String reason) {
    return new ConnectionTestResult(false, connectorType, null, reason);
  }
}
