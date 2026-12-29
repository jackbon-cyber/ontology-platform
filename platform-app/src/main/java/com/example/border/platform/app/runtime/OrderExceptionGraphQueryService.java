package com.example.border.platform.app.runtime;

import com.example.border.platform.runtime.instance.ObjectInstance;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 基于持久化实例的关系图遍历服务。
 *
 * <p>施加深度与节点上限，避免订单与工单关系出现环时无限遍历。
 */
public final class OrderExceptionGraphQueryService {

  /** 最大遍历深度。 */
  public static final int MAX_DEPTH = 10;

  /** 最大遍历节点数。 */
  public static final int MAX_NODES = 100;

  /** 超限异常。 */
  public static final class LimitExceededException extends IllegalArgumentException {
    public LimitExceededException(String message) {
      super(message);
    }
  }

  private final ProductionOntologyStore store;

  /**
   * 构造图遍历服务。
   *
   * @param store 生产实例仓储
   */
  public OrderExceptionGraphQueryService(ProductionOntologyStore store) {
    this.store = store;
  }

  /**
   * 沿出边遍历。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param startId 起点对象 id
   * @param maxDepth 深度上限
   * @param maxNodes 节点上限
   * @return 按层去重后的对象 id 列表
   */
  public List<String> traverse(
      String tenant, String workspace, String startId, int maxDepth, int maxNodes) {
    if (maxDepth <= 0 || maxDepth > MAX_DEPTH) {
      throw new LimitExceededException("深度超出上限: " + MAX_DEPTH);
    }
    if (maxNodes <= 0 || maxNodes > MAX_NODES) {
      throw new LimitExceededException("节点数超出上限: " + MAX_NODES);
    }
    Set<String> visited = new LinkedHashSet<>();
    List<String> frontier = new ArrayList<>(List.of(startId));
    visited.add(startId);
    for (int depth = 0; depth < maxDepth; depth++) {
      List<String> next = new ArrayList<>();
      for (String nodeId : frontier) {
        for (var relationship : store.findRelationshipsFrom(tenant, workspace, nodeId)) {
          if (visited.add(relationship.toObjectId())) {
            next.add(relationship.toObjectId());
            if (visited.size() > maxNodes) {
              throw new LimitExceededException("节点数超出上限: " + maxNodes);
            }
          }
        }
      }
      if (next.isEmpty()) {
        break;
      }
      frontier = next;
    }
    return new ArrayList<>(visited);
  }

  /**
   * 按业务属性等值条件查询。
   *
   * @param tenant 租户
   * @param workspace 工作空间
   * @param objectType 对象类型
   * @param conditions 等值条件
   * @return 匹配的对象实例列表
   */
  public List<ObjectInstance> query(
      String tenant, String workspace, String objectType, Map<String, Object> conditions) {
    return store.queryByProperties(tenant, workspace, objectType,
        Objects.requireNonNullElse(conditions, Map.of()));
  }
}
