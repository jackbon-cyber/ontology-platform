package com.example.border.platform.runtime.graph;

import java.util.List;

/**
 * 路径查询结果。
 *
 * @param nodeIds          从起点到终点的对象 id
 * @param relationshipTypes 依次经过的关系类型
 */
public record GraphPath(List<String> nodeIds, List<String> relationshipTypes) {

  public GraphPath {
    nodeIds = nodeIds == null ? List.of() : List.copyOf(nodeIds);
    relationshipTypes = relationshipTypes == null ? List.of() : List.copyOf(relationshipTypes);
  }
}
