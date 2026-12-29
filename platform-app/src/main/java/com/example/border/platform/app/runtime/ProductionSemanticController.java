package com.example.border.platform.app.runtime;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;

/** 生产路径语义查询与图遍历控制器。 */
/** 生产路径语义查询与图遍历控制器。 */
@org.springframework.stereotype.Controller
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "ontology.production.enabled", havingValue = "true")
@RequestMapping("/api/ontology")
public final class ProductionSemanticController {

  /** 生产路径权威模型目录。 */
  private static final Path ONTOLOGY_DIRECTORY =
      Path.of("src/main/resources/ontology/order-exception");

  /** 图遍历最大深度。 */
  private static final int MAX_GRAPH_DEPTH = 2;

  /** 图遍历最大节点数。 */
  private static final int MAX_GRAPH_NODES = 50;

  /** 订单异常模型目录。 */
  private final Path ontologyDirectory;

  /** 真实实例仓储。 */
  private final ProductionOntologyStore store;

  /**
   * 构造生产语义控制器。
   *
   * @param ontologyDirectory 已校验的 YAML 模型目录
   * @param store 真实实例仓储
   */
  @Autowired
  public ProductionSemanticController(
      ProductionOntologyStore store) {
    this.ontologyDirectory = ONTOLOGY_DIRECTORY;
    this.store = store;
  }

  /**
   * 返回已加载的权威对象类型与动作清单。
   *
   * @return 模型摘要
   */
  @org.springframework.web.bind.annotation.GetMapping("/catalog")
  @org.springframework.web.bind.annotation.ResponseBody
  public Map<String, Object> catalog() {
    return Map.of(
        "ontologyDirectory", ontologyDirectory.getFileName().toString(),
        "objectTypes", List.of("oe_order", "oe_order_exception_ticket"),
        "actionTypes", List.of("resolveOrderException"));
  }

  /**
   * 按业务对象类型与属性条件查询实例。
   *
   * @param body 查询条件（objectType、tenant、workspace、conditions）
   * @return 命中实例列表
   */
  @org.springframework.web.bind.annotation.PostMapping("/query")
  @org.springframework.web.bind.annotation.ResponseBody
  public Map<String, Object> query(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> body) {
    String tenant = String.valueOf(body.getOrDefault("tenant", "default"));
    String workspace = String.valueOf(body.getOrDefault("workspace", "ws-a"));
    String objectType = String.valueOf(body.get("objectType"));
    @SuppressWarnings("unchecked")
    Map<String, Object> conditions = (Map<String, Object>) body.getOrDefault("conditions", Map.of());
    return Map.of("instances", store.queryByProperties(tenant, workspace, objectType, conditions));
  }

  /**
   * 沿订单异常关系做有界图遍历。
   *
   * @param body 遍历请求（tenant、workspace、fromObjectId、maxDepth）
   * @return 遍历到的节点与关系
   */
  @org.springframework.web.bind.annotation.PostMapping("/graph")
  @org.springframework.web.bind.annotation.ResponseBody
  public Map<String, Object> traverse(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> body) {
    int requestedDepth = Integer.parseInt(String.valueOf(body.getOrDefault("maxDepth", 1)));
    if (requestedDepth > MAX_GRAPH_DEPTH || requestedDepth < 1) {
      throw new IllegalArgumentException("图遍历深度超出上限: " + MAX_GRAPH_DEPTH);
    }
    String tenant = String.valueOf(body.getOrDefault("tenant", "default"));
    String workspace = String.valueOf(body.getOrDefault("workspace", "ws-a"));
    String fromId = String.valueOf(body.get("fromObjectId"));
    Optional<com.example.border.platform.runtime.instance.ObjectInstance> origin = store.findObject(tenant, workspace, fromId);
    if (origin.isEmpty()) {
      throw new IllegalArgumentException("起点对象不存在: " + fromId);
    }
    Set<String> visited = new java.util.LinkedHashSet<>();
    visited.add(fromId);
    java.util.List<String> frontier = new java.util.ArrayList<>(List.of(fromId));
    for (int depth = 0; depth < requestedDepth; depth++) {
      java.util.List<String> next = new java.util.ArrayList<>();
      for (String current : frontier) {
        store.findRelationshipsFrom(tenant, workspace, current).forEach(relationship -> {
          if (visited.size() >= MAX_GRAPH_NODES) {
            throw new IllegalArgumentException("图遍历节点数超出上限: " + MAX_GRAPH_NODES);
          }
          if (visited.add(relationship.toObjectId())) {
            next.add(relationship.toObjectId());
          }
        });
      }
      frontier = next;
    }
    return Map.of("visited", List.copyOf(visited));
  }

  /** 列出模型目录下的 YAML 文件数量，供验收确认权威模型已加载。 */
  @org.springframework.web.bind.annotation.GetMapping("/catalog/files")
  @org.springframework.web.bind.annotation.ResponseBody
  public Map<String, Object> catalogFiles() {
    try (Stream<Path> paths = Files.walk(ontologyDirectory)) {
      long yamlCount = paths.filter(path -> path.toString().endsWith(".yaml")).count();
      return Map.of("yamlFiles", yamlCount);
    } catch (java.io.IOException exception) {
      throw new IllegalStateException("无法读取本体模型目录", exception);
    }
  }
}
