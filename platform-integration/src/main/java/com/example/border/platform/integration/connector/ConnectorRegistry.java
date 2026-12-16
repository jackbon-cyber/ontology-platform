package com.example.border.platform.integration.connector;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 连接器注册表。
 *
 * <p>规格的验收点是「新增连接器不需修改 ontology-core」。因此这里是平台层的
 * 开放集合：核心代码不认识任何具体实现，只按类型字符串查找。
 * 生产环境里由 Spring 注入全部 {@link OntologyConnector} Bean，
 * 内存实现则用于测试与工具场景。
 */
public class ConnectorRegistry {

  private final Map<String, OntologyConnector> connectors = new LinkedHashMap<>();

  /**
   * 注册一个连接器。
   *
   * @param connector 连接器
   * @throws IllegalArgumentException 同类型已注册
   */
  public void register(OntologyConnector connector) {
    if (connector == null) {
      throw new IllegalArgumentException("连接器不能为空");
    }
    String type = connector.getType();
    if (connectors.putIfAbsent(type, connector) != null) {
      throw new IllegalArgumentException("连接器类型已注册: " + type);
    }
  }

  /** 按类型查找，未注册返回空。 */
  public Optional<OntologyConnector> find(String type) {
    return Optional.ofNullable(connectors.get(type));
  }

  /** 已注册的类型，按注册顺序。 */
  public List<String> types() {
    return List.copyOf(connectors.keySet());
  }
}
