package com.example.border.platform.runtime.graph;

import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import com.example.border.platform.runtime.instance.RelationshipInstanceStore;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 图查询服务：一跳、多跳、反向、子图与路径。
 *
 * <p>用 BFS 而不是 DFS：业务问题通常是「几跳之内能到哪些对象」，
 * BFS 保证先拿到近邻；深度上限与节点上限在入队时检查，
 * 避免一次请求把整个图铺开拖垮系统。
 */
public class GraphQueryService {

  /** 最大允许跳数。 */
  public static final int MAX_DEPTH = 10;

  private final ObjectInstanceStore objects;
  private final RelationshipInstanceStore relationships;

  public GraphQueryService(
      ObjectInstanceStore objects, RelationshipInstanceStore relationships) {
    this.objects = objects;
    this.relationships = relationships;
  }

  /**
   * 遍历图。
   *
   * @param workspace 当前 Workspace
   * @param request   遍历请求
   * @return 遍历结果
   * @throws GraphQueryException 起点不存在或深度越界
   */
  public GraphResult traverse(WorkspaceId workspace, GraphRequest request) {
    if (request.maxDepth() > MAX_DEPTH) {
      throw new GraphQueryException(
          "请求深度 " + request.maxDepth() + " 超过上限 " + MAX_DEPTH);
    }
    ObjectInstance start = objects.find(workspace, request.startNodeId())
        .orElseThrow(() -> new GraphQueryException(
            "起点对象不存在: " + request.startNodeId()));

    int nodeLimit = request.maxNodes() > 0 ? request.maxNodes() : GraphRequest.DEFAULT_MAX_NODES;
    List<GraphNode> nodes = new ArrayList<>();
    List<GraphEdge> edges = new ArrayList<>();
    Set<String> visited = new LinkedHashSet<>();
    visited.add(start.id());

    record Level(String id, int depth) {}
    Deque<Level> queue = new ArrayDeque<>();
    queue.add(new Level(start.id(), 0));
    boolean truncated = false;

    while (!queue.isEmpty()) {
      Level current = queue.remove();
      if (current.depth() >= request.maxDepth()) {
        continue;
      }
      for (RelationshipInstance edge : adjacent(workspace, current.id(), request.direction())) {
        if (!request.allows(edge.relationshipType())) {
          continue;
        }
        String nextId = otherEnd(edge, current.id());
        if (visited.contains(nextId)) {
          continue;
        }
        if (nodes.size() >= nodeLimit) {
          truncated = true;
          break;
        }
        Optional<ObjectInstance> nextObject = objects.find(workspace, nextId);
        if (nextObject.isEmpty()) {
          continue;
        }
        visited.add(nextId);
        nodes.add(new GraphNode(nextId, nextObject.get().objectType(), current.depth() + 1));
        edges.add(new GraphEdge(
            edge.id(), edge.relationshipType(), edge.fromObjectId(), edge.toObjectId(),
            current.depth() + 1));
        queue.add(new Level(nextId, current.depth() + 1));
      }
      if (truncated) {
        break;
      }
    }
    return new GraphResult(nodes, edges, truncated);
  }

  /**
   * 查询两点间路径。
   *
   * @param workspace 当前 Workspace
   * @param fromId    起点
   * @param toId      终点
   * @param maxDepth  最大深度
   * @return 路径；不可达返回 null
   * @throws GraphQueryException 深度越界或起点不存在
   */
  public GraphPath path(WorkspaceId workspace, String fromId, String toId, int maxDepth) {
    if (maxDepth > MAX_DEPTH) {
      throw new GraphQueryException("请求深度 " + maxDepth + " 超过上限 " + MAX_DEPTH);
    }
    if (objects.find(workspace, fromId).isEmpty()) {
      throw new GraphQueryException("起点对象不存在: " + fromId);
    }
    record State(String id, List<String> nodes, List<String> types) {}
    Deque<State> queue = new ArrayDeque<>();
    queue.add(new State(fromId, List.of(fromId), List.of()));
    Set<String> visited = new LinkedHashSet<>();
    visited.add(fromId);

    while (!queue.isEmpty()) {
      State current = queue.remove();
      if (current.nodes().size() - 1 >= maxDepth) {
        continue;
      }
      for (RelationshipInstance edge : relationships.findFrom(workspace, current.id())) {
        String nextId = edge.toObjectId();
        if (visited.contains(nextId) || objects.find(workspace, nextId).isEmpty()) {
          continue;
        }
        List<String> nodes = new ArrayList<>(current.nodes());
        nodes.add(nextId);
        List<String> types = new ArrayList<>(current.types());
        types.add(edge.relationshipType());
        if (nextId.equals(toId)) {
          return new GraphPath(nodes, types);
        }
        visited.add(nextId);
        queue.add(new State(nextId, nodes, types));
      }
    }
    return null;
  }

  private List<RelationshipInstance> adjacent(
      WorkspaceId workspace, String nodeId, GraphDirection direction) {
    List<RelationshipInstance> result = new ArrayList<>();
    if (direction == GraphDirection.OUTGOING || direction == GraphDirection.BOTH) {
      result.addAll(relationships.findFrom(workspace, nodeId));
    }
    if (direction == GraphDirection.INCOMING || direction == GraphDirection.BOTH) {
      result.addAll(relationships.findTo(workspace, nodeId));
    }
    return result;
  }

  private static String otherEnd(RelationshipInstance edge, String currentId) {
    return edge.fromObjectId().equals(currentId) ? edge.toObjectId() : edge.fromObjectId();
  }
}
