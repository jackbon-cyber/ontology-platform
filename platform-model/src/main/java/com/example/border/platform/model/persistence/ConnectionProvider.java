package com.example.border.platform.model.persistence;

import java.sql.Connection;

/** 提供数据库连接；由部署环境决定连接来源（连接池或测试容器）。 */
@FunctionalInterface
public interface ConnectionProvider {

  /**
   * 取得一个连接。
   *
   * @return 连接，调用方负责关闭
   * @throws java.sql.SQLException 无法建立连接
   */
  Connection get() throws java.sql.SQLException;
}
