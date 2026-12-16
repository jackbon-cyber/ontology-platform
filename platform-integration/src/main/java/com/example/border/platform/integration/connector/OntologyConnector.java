package com.example.border.platform.integration.connector;

import java.util.List;
import java.util.Map;

/**
 * 统一的数据源连接器接口。
 *
 * <p>规格要求所有连接器实现同一组方法，且新增数据源类型不得修改本体核心。
 * 因此本接口只依赖 JDK 类型，不依赖任何厂商 API：新增 Oracle 连接器
 * 只需在本包下新增一个实现并注册到 {@link ConnectorRegistry}。
 *
 * <p><b>错误约定</b>：{@link #testConnection()} 与 {@link #getHealthStatus()}
 * 不抛异常，而是返回带原因的结果。理由是不可用是常态（网络断开、鉴权过期），
 * 调用方需要的是「为什么」，而不是一个栈。
 */
public interface OntologyConnector {

  /** 建立连接。失败时抛出 {@link ConnectorException}。 */
  void connect();

  /** 释放连接。必须幂等，重复调用不报错。 */
  void disconnect();

  /**
   * 测试连通性，不抛异常。
   *
   * @return 成功时带数据库版本，失败时带可定位原因
   */
  ConnectionTestResult testConnection();

  /** 列出可访问的 schema（或数据库）名称。 */
  List<String> discoverSchemas();

  /**
   * 读取指定 schema 的结构。
   *
   * @param schema schema 名称
   * @return 表与列的描述；schema 不存在时返回空表列表
   */
  SchemaDescriptor getSchema(String schema);

  /** 按请求读取数据行。 */
  List<Map<String, Object>> readData(ReadRequest request);

  /**
   * 执行查询。
   *
   * @param query      查询语句，支持 {@code :name} 形式的命名参数
   * @param parameters 命名参数取值
   * @return 列与行；非查询语句返回空结果
   */
  QueryResult executeQuery(String query, Map<String, Object> parameters);

  /** 该连接器支持的能力。 */
  ConnectorCapabilities getCapabilities();

  /** 当前健康状态，不抛异常。 */
  HealthStatus getHealthStatus();

  /** 连接器类型标识，如 {@code postgresql}、{@code mysql}。 */
  String getType();
}
