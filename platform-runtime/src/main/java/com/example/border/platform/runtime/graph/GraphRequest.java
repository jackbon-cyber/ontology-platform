package com.example.border.platform.runtime.graph;

import java.util.List;

/**
 * 图遍历请求。
 *
 * @param startNodeId       起点对象 id
 * @param maxDepth          最大跳数
 * @param direction         遍历方向
 * @param relationshipTypes 允许的关系类型；为空表示全部
 * @param maxNodes          最多返回节点数；0 表示用服务默认值
 */
public record GraphRequest(
    String startNodeId,
    int maxDepth,
    GraphDirection direction,
    List<String> relationshipTypes,
    int maxNodes) {

  /** 默认关系类型与节点上限。 */
  public static final int DEFAULT_MAX_NODES = 1000;

  public GraphRequest {
    if (startNodeId == null || startNodeId.isBlank()) {
      throw new IllegalArgumentException("起点对象 id 不能为空");
    }
    if (maxDepth < 1) {
      throw new IllegalArgumentException("最大跳数必须为正数");
    }
    direction = direction == null ? GraphDirection.OUTGOING : direction;
    relationshipTypes = relationshipTypes == null ? List.of() : List.copyOf(relationshipTypes);
    if (maxNodes < 0) {
      throw new IllegalArgumentException("节点上限不能为负");
    }
  }

  public GraphRequest(String startNodeId, int maxDepth, GraphDirection direction) {
    this(startNodeId, maxDepth, direction, List.of(), DEFAULT_MAX_NODES);
  }

  public GraphRequest(
      String startNodeId, int maxDepth, GraphDirection direction, List<String> relationshipTypes) {
    this(startNodeId, maxDepth, direction, relationshipTypes, DEFAULT_MAX_NODES);
  }

  /** 是否允许该关系类型。 */
  public boolean allows(String relationshipType) {
    return relationshipTypes.isEmpty() || relationshipTypes.contains(relationshipType);
  }
}
