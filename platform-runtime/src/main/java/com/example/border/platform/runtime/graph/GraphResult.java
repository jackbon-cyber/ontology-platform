package com.example.border.platform.runtime.graph;

import java.util.List;

/**
 * 图遍历结果。
 *
 * @param nodes     访问的节点，按发现顺序
 * @param edges     经过的边，按发现顺序
 * @param truncated 是否因节点上限被截断
 */
public record GraphResult(List<GraphNode> nodes, List<GraphEdge> edges, boolean truncated) {

  public GraphResult {
    nodes = nodes == null ? List.of() : List.copyOf(nodes);
    edges = edges == null ? List.of() : List.copyOf(edges);
  }

  /** 空结果。 */
  public static GraphResult empty() {
    return new GraphResult(List.of(), List.of(), false);
  }
}
