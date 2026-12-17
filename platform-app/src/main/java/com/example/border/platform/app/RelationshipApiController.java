package com.example.border.platform.app;

import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.model.relationship.Cardinality;
import com.example.border.platform.model.relationship.RelationshipType;
import com.example.border.platform.model.relationship.RelationshipTypeStore;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import com.example.border.platform.runtime.instance.RelationshipInstance;
import com.example.border.platform.runtime.instance.RelationshipInstanceStore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 关系类型与关系实例的 REST 端点。
 *
 * <p>只是协议适配：关系类型的存储用 {@link RelationshipTypeStore}，
 * 关系实例复用 {@code platform-runtime} 已有的 {@link RelationshipInstanceStore}，
 * 后者本身就会拒绝指向不存在对象的两端。
 */
@RestController
@RequestMapping("/api/model")
public class RelationshipApiController {

  /** 默认 Workspace。 */
  static final String DEFAULT_WORKSPACE = ModelApiController.DEFAULT_WORKSPACE;

  private final RelationshipTypeStore types = new RelationshipTypeStore();

  /** 对象实例库与关系实例库；两者共享同一对象库以保证端点校验有效。 */
  private final ObjectInstanceStore objects = new ObjectInstanceStore();

  private final RelationshipInstanceStore relationships = new RelationshipInstanceStore(objects);

  /** 对象类型是否存在，复用模型控制器的草稿定义。 */
  private final ModelApiController models;

  /** 已预置过演示数据的 Workspace，避免重复写入。 */
  private final java.util.Set<String> seededWorkspaces = java.util.concurrent.ConcurrentHashMap.newKeySet();

  public RelationshipApiController(ModelApiController models) {
    this.models = models;
  }

  /**
   * 为某个 Workspace 预置演示实例。
   *
   * <p>为什么按 Workspace 惰性预置：对象实例按 Workspace 隔离，
   * 只在默认 Workspace 写入会让其他 Workspace 查到空列表，
   * 看上去像「实例浏览坏了」，实际是种子数据没写进去。
   *
   * @param workspace Workspace 标识
   */
  private void ensureSeeded(String workspace) {
    if (!seededWorkspaces.add(workspace)) {
      return;
    }
    WorkspaceId id = WorkspaceId.of(workspace);
    objects.save(id, new ObjectInstance("cust-1", "Customer", Map.of("name", "华东制造"), 1));
    objects.save(id, new ObjectInstance("order-1", "Order", Map.of("amount", "12800"), 1));
  }

  /**
   * 列出关系类型。
   *
   * @param workspace Workspace 标识
   * @return 关系类型列表
   */
  @GetMapping("/relationship-types")
  public List<RelationshipType> listRelationshipTypes(
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return types.all(workspace);
  }

  /**
   * 查看单个关系类型。
   *
   * @param id        关系类型标识
   * @param workspace Workspace 标识
   * @return 关系类型
   */
  @GetMapping("/relationship-types/{id}")
  public RelationshipType getRelationshipType(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return types.find(workspace, id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "关系类型不存在"));
  }

  /**
   * 创建或更新关系类型。
   *
   * @param body      关系类型字段
   * @param workspace Workspace 标识
   * @return 保存后的关系类型
   */
  @PostMapping("/relationship-types")
  public RelationshipType createRelationshipType(
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    String source = text(body, "sourceObjectType");
    String target = text(body, "targetObjectType");
    requireObjectType(workspace, source);
    requireObjectType(workspace, target);

    RelationshipType type;
    try {
      type = new RelationshipType(
          text(body, "id"), source, target,
          Cardinality.parse(text(body, "cardinality")),
          text(body, "reverseName"));
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    try {
      types.save(workspace, type);
    } catch (IllegalStateException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
    }
    return type;
  }

  /**
   * 删除关系类型。
   *
   * @param id        关系类型标识
   * @param workspace Workspace 标识
   * @return 空响应
   */
  @DeleteMapping("/relationship-types/{id}")
  public ResponseEntity<Void> deleteRelationshipType(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    if (!types.delete(workspace, id)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "关系类型不存在");
    }
    return ResponseEntity.ok().build();
  }

  /**
   * 录入关系实例。
   *
   * @param body      关系实例字段
   * @param workspace Workspace 标识
   * @return 保存后的关系实例
   */
  @PostMapping("/relationship-instances")
  public RelationshipInstance createRelationshipInstance(
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    String relationshipType = text(body, "relationshipType");
    if (types.find(workspace, relationshipType).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "关系类型未定义: " + relationshipType);
    }
    RelationshipInstance instance;
    try {
      instance = new RelationshipInstance(
          text(body, "id"), relationshipType,
          text(body, "fromObjectId"), text(body, "fromObjectType"),
          text(body, "toObjectId"), text(body, "toObjectType"));
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
    }
    try {
      ensureSeeded(workspace);
      relationships.save(WorkspaceId.of(workspace), instance);
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
    }
    return instance;
  }

  /**
   * 按对象查询关系实例。
   *
   * @param objectId  对象实例标识；缺省时返回全部
   * @param workspace Workspace 标识
   * @return 关系实例列表
   */
  @GetMapping("/relationship-instances")
  public List<RelationshipInstance> listRelationshipInstances(
      @RequestParam(name = "objectId", required = false) final String objectId,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    if (objectId == null || objectId.isBlank()) {
      // 没有端点过滤条件时不返回全量：关系实例数量无上限，全量返回会拖垮界面。
      return List.of();
    }
    WorkspaceId id = WorkspaceId.of(workspace);
    ensureSeeded(workspace);
    List<RelationshipInstance> result = new ArrayList<>(relationships.findFrom(id, objectId));
    relationships.findTo(id, objectId).stream()
        .filter(relationship -> !result.contains(relationship))
        .forEach(result::add);
    return result;
  }

  /** 取必填文本字段，缺失时 400。 */
  private static String text(Map<String, Object> body, String key) {
    Object value = body.get(key);
    if (value == null || String.valueOf(value).isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "缺少字段: " + key);
    }
    return String.valueOf(value);
  }

  /** 对象类型必须已定义。 */
  private void requireObjectType(String workspace, String objectType) {
    boolean exists = models.draft(workspace).containsKey(objectType);
    if (!exists) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "对象类型不存在: " + objectType);
    }
  }

  /**
   * 按对象类型列出实例。
   *
   * <p>复用 {@link ObjectInstanceStore#listByType}，不重新实现过滤逻辑。
   *
   * @param id        对象类型标识
   * @param workspace Workspace 标识
   * @return 实例列表
   */
  @GetMapping("/object-types/{id}/instances")
  public List<ObjectInstance> listInstances(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    ensureSeeded(workspace);
    return objects.listByType(WorkspaceId.of(workspace), id);
  }

  /**
   * 关系类型摘要，供图视图使用。
   *
   * @param workspace Workspace 标识
   * @return 源类型、目标类型与关系标识
   */
  @GetMapping("/relationship-graph")
  public Map<String, Object> relationshipGraph(
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    List<Map<String, String>> edges = types.all(workspace).stream()
        .map(type -> Map.of(
            "id", type.id(),
            "source", type.sourceObjectType(),
            "target", type.targetObjectType(),
            "label", type.id()))
        .toList();
    Map<String, Object> graph = new LinkedHashMap<>();
    graph.put("nodes", new ArrayList<>(models.draft(workspace).keySet()));
    graph.put("edges", edges);
    return graph;
  }
}
