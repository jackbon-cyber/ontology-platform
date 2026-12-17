package com.example.border.platform.app;

import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.model.diff.Change;
import com.example.border.platform.model.diff.DependencyGraph;
import com.example.border.platform.model.diff.DependencyKind;
import com.example.border.platform.model.diff.ImpactAnalysis;
import com.example.border.platform.model.diff.ImpactItem;
import com.example.border.platform.model.diff.ImpactReport;
import com.example.border.platform.model.diff.ModelDiff;
import com.example.border.platform.model.diff.ModelSnapshot;
import com.example.border.platform.model.registry.InMemoryModelRegistry;
import com.example.border.platform.model.registry.ModelVersion;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Studio 建模工作台使用的模型 REST 端点。
 *
 * <p>为什么放在 app 模块而不是 model 模块：这里只做协议适配（HTTP 入参出参），
 * 差异计算与影响分析全部复用 {@code platform-model} 已有的
 * {@link ModelDiff}、{@link ImpactAnalysis}、{@link DependencyGraph}，
 * 不重新实现一套平行逻辑。
 *
 * <p>草稿模型按 Workspace 隔离保存在内存中，发布前的预览基于「草稿快照 vs
 * 当前服务中版本」计算真实差异。
 */
@RestController
@RequestMapping("/api/model")
public class ModelApiController {

  /** 默认 Workspace；前端未指定时使用。 */
  static final String DEFAULT_WORKSPACE = "ws-a";

  /** 已发布版本的初始内容标识。 */
  static final String BASELINE_VERSION = "v1";

  /** 每个 Workspace 的草稿模型：对象类型 → (属性名 → 属性类型)。 */
  private final Map<String, Map<String, Map<String, String>>> draftsByWorkspace =
      new LinkedHashMap<>();

  /** 每个 Workspace 已发布的基线快照。 */
  private final Map<String, ModelSnapshot> publishedByWorkspace = new LinkedHashMap<>();

  /** 每个 Workspace 的依赖图，用于发布前影响分析。 */
  private final Map<String, DependencyGraph> graphByWorkspace = new LinkedHashMap<>();

  /** 模型版本仓库，复用已有实现验证发布链路的版本快照。 */
  private final InMemoryModelRegistry registry = new InMemoryModelRegistry();

  /** 对象类型的中文显示名。 */
  private static final Map<String, String> DISPLAY_NAMES = Map.of(
      "Customer", "客户",
      "Order", "订单",
      "Payment", "支付");

  /** 属性类型的中文说明。 */
  private static final Map<String, String> TYPE_LABELS = Map.of(
      "string", "文本",
      "decimal", "金额",
      "integer", "整数");

  /** 构造时装入默认 Workspace 的种子模型。 */
  public ModelApiController() {
    seedWorkspace(DEFAULT_WORKSPACE);
  }

  /**
   * 左栏：列出对象类型。
   *
   * @param workspace Workspace 标识
   * @return 对象类型摘要列表
   */
  @GetMapping("/object-types")
  public List<Map<String, String>> listObjectTypes(
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return draft(workspace).keySet().stream()
        .map(id -> Map.of("id", id, "name", DISPLAY_NAMES.getOrDefault(id, id)))
        .toList();
  }

  /**
   * 中栏：按标识取对象类型详情。
   *
   * @param id        对象类型标识
   * @param workspace Workspace 标识
   * @return 详情；不存在时返回 {@code null}（HTTP 200 + 空体，前端据此显示空态）
   */
  @GetMapping("/object-types/{id}")
  public Map<String, Object> getObjectType(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    Map<String, String> properties = draft(workspace).get(id);
    if (properties == null) {
      return null;
    }
    List<Map<String, Object>> propertyList = new ArrayList<>();
    properties.forEach((name, type) -> propertyList.add(Map.of(
        "name", name,
        "type", type,
        "required", true,
        "description", TYPE_LABELS.getOrDefault(type, type))));
    Map<String, Object> detail = new LinkedHashMap<>();
    detail.put("id", id);
    detail.put("name", DISPLAY_NAMES.getOrDefault(id, id));
    detail.put("properties", propertyList);
    return detail;
  }

  /**
   * 右栏：模型校验。
   *
   * <p>校验规则刻意保守：属性类型为空、对象类型没有任何属性、对象类型名为空，
   * 都是会影响运行时的错误。
   *
   * @param workspace Workspace 标识
   * @return 校验问题列表，空列表表示通过
   */
  @GetMapping("/validation")
  public List<Map<String, String>> validate(@RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    List<Map<String, String>> issues = new ArrayList<>();
    draft(workspace).forEach((type, properties) -> {
      if (type == null || type.isBlank()) {
        issues.add(Map.of("path", "?", "message", "对象类型标识为空",
            "severity", "ERROR"));
        return;
      }
      if (properties.isEmpty()) {
        issues.add(Map.of("path", type, "message", "对象类型没有任何属性",
            "severity", "ERROR"));
      }
      properties.forEach((name, propertyType) -> {
        if (propertyType == null || propertyType.isBlank()) {
          issues.add(Map.of("path", type + "." + name, "message", "属性类型缺失",
              "severity", "ERROR"));
        }
      });
    });
    return issues;
  }

  /**
   * 右栏：发布确认预览，返回变更与影响清单。
   *
   * <p>差异来自 {@link ModelDiff#between}（草稿 vs 已发布基线），
   * 影响清单来自 {@link ImpactAnalysis#analyze}（差异 × 依赖图），
   * 两者都是 platform-model 的既有实现。
   *
   * @param workspace Workspace 标识
   * @return 变更与影响
   */
  @GetMapping("/publish-preview")
  public Map<String, Object> previewPublish(@RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    ModelSnapshot before = publishedSnapshot(workspace);
    ModelSnapshot after = ModelSnapshot.of(draft(workspace));
    ModelDiff diff = ModelDiff.between(before, after);
    ImpactReport report = ImpactAnalysis.analyze(diff, graph(workspace));

    List<Map<String, String>> changes = diff.changes().stream()
        .map(change -> Map.<String, String>of(
            "path", change.propertyPath(),
            "description", change.describe(),
            "compatibility", change.compatibility().name()))
        .toList();

    List<Map<String, String>> impacts = report.items().stream()
        .map(item -> Map.of(
            "kind", item.dependent().kind().name(),
            "name", item.dependent().name(),
            "compatibility", item.compatibility().name()))
        .toList();

    Map<String, Object> preview = new LinkedHashMap<>();
    preview.put("changes", changes);
    preview.put("impacts", impacts);
    preview.put("requiresManualReview", report.requiresManualReview());
    preview.put("summary", report.summary());
    return preview;
  }

  /**
   * 属性维护端点，支持两种请求体形状：
   *
   * <ul>
   *   <li>{@code {"properties": {"name": "string"}}}：整体覆盖该对象类型的属性表（旧行为，保持兼容）；
   *   <li>{@code {"name": "vipLevel", "type": "string"}}：新增或更新单个属性。
   * </ul>
   *
   * <p>为什么用请求体形状而不是新增路径来区分：既有调用方与测试已经在用覆盖语义，
   * 换路径会破坏它们；而单个属性的增改是界面上最常用的操作，值得同一入口支持。
   *
   * @param id        对象类型标识
   * @param body      请求体
   * @param workspace Workspace 标识
   * @return 写入后的属性表
   * @throws ResponseStatusException 缺少属性名或类型时 400
   */
  @PostMapping("/object-types/{id}/properties")
  public Map<String, String> updateProperties(
      @PathVariable("id") String id,
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    Map<String, Map<String, String>> draft = draft(workspace);
    if (body.containsKey("properties")) {
      Object raw = body.get("properties");
      Map<String, String> properties = new LinkedHashMap<>();
      if (raw instanceof Map<?, ?> map) {
        map.forEach((key, value) -> properties.put(String.valueOf(key), String.valueOf(value)));
      }
      draft.put(id, properties);
      return properties;
    }

    String name = body.get("name") == null ? null : String.valueOf(body.get("name"));
    String type = body.get("type") == null ? null : String.valueOf(body.get("type"));
    if (name == null || name.isBlank() || type == null || type.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "属性名与类型不能为空");
    }
    Map<String, String> properties =
        draft.computeIfAbsent(id, key -> new LinkedHashMap<>());
    properties.put(name, type);
    return properties;
  }

  /**
   * 修改单个属性的类型。
   *
   * @param id        对象类型标识
   * @param name      属性名
   * @param body      {@code {"type": "integer"}}
   * @param workspace Workspace 标识
   * @return 更新后的属性表
   * @throws ResponseStatusException 对象类型或属性不存在时 404，类型为空时 400
   */
  @PutMapping("/object-types/{id}/properties/{name}")
  public Map<String, String> updatePropertyType(
      @PathVariable("id") String id,
      @PathVariable("name") String name,
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    Map<String, String> properties = draft(workspace).get(id);
    if (properties == null || !properties.containsKey(name)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "属性不存在");
    }
    String type = body.get("type") == null ? null : String.valueOf(body.get("type"));
    if (type == null || type.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "类型不能为空");
    }
    properties.put(name, type);
    return properties;
  }

  /**
   * 删除单个属性。
   *
   * <p>被依赖图引用时拒绝：依赖图里登记的是属性全名（{@code Customer.creditLevel}），
   * 删除后引用它的规则或动作会在运行时才炸，代价远高于此处拒绝。
   *
   * @param id        对象类型标识
   * @param name      属性名
   * @param workspace Workspace 标识
   * @return 空响应
   * @throws ResponseStatusException 属性不存在时 404，被引用时 409
   */
  @DeleteMapping("/object-types/{id}/properties/{name}")
  public ResponseEntity<Map<String, Object>> deleteProperty(
      @PathVariable("id") String id,
      @PathVariable("name") String name,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    Map<String, String> properties = draft(workspace).get(id);
    if (properties == null || !properties.containsKey(name)) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "属性不存在");
    }
    String propertyPath = id + "." + name;
    List<String> dependents = graph(workspace).dependentsOf(propertyPath).stream()
        .map(dependent -> dependent.kind() + " " + dependent.name())
        .toList();
    if (!dependents.isEmpty()) {
      Map<String, Object> conflict = new LinkedHashMap<>();
      conflict.put("path", propertyPath);
      conflict.put("dependents", dependents);
      conflict.put("message",
          "属性 " + propertyPath + " 仍被以下依赖引用，无法删除：" + String.join(", ", dependents));
      return ResponseEntity.status(HttpStatus.CONFLICT).body(conflict);
    }
    properties.remove(name);
    return ResponseEntity.ok().build();
  }

  /**
   * 维护端点：把当前草稿发布为基线，并登记到版本仓库。
   *
   * @param workspace Workspace 标识
   * @return 新基线版本号
   */
  @PostMapping("/publish")
  public Map<String, String> publish(@RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    ModelSnapshot snapshot = ModelSnapshot.of(draft(workspace));
    publishedByWorkspace.put(workspace, snapshot);
    String version = "v" + (registry.versions(WorkspaceId.of(workspace)).size() + 1);
    Map<String, String> content = new LinkedHashMap<>();
    snapshot.types().forEach((type, properties) ->
        content.put(type, properties.toString()));
    ModelVersion registered =
        registry.register(WorkspaceId.of(workspace), version, content);
    return Map.of("version", registered.version());
  }

  /** 取或初始化某 Workspace 的草稿。 */
  /**
   * 取或初始化某 Workspace 的草稿。
   *
   * <p>包内可见：同一模块内其他控制器（关系、事件）需要读取对象类型定义，
   * 但不应各自维护一份副本。
   */
  Map<String, Map<String, String>> draft(String workspace) {
    return draftsByWorkspace.computeIfAbsent(workspace, this::initialDraft);
  }

  /** 取已发布基线快照；尚无发布时用种子快照。 */
  private ModelSnapshot publishedSnapshot(String workspace) {
    return publishedByWorkspace.computeIfAbsent(workspace,
        key -> ModelSnapshot.of(initialDraft(key)));
  }

  /** 取或初始化依赖图。 */
  private DependencyGraph graph(String workspace) {
    return graphByWorkspace.computeIfAbsent(workspace, key -> new DependencyGraph()
        .add("Customer.name", DependencyKind.AGENT, "agent-platform")
        .add("Customer.creditLevel", DependencyKind.RULE, "credit-risk-rule")
        .add("Order.amount", DependencyKind.ACTION, "CreateFollowUp")
        .add("Order.status", DependencyKind.QUERY, "order-status-query"));
  }

  /** 初始草稿：与前端工作台的种子模型保持一致。 */
  private Map<String, Map<String, String>> initialDraft(String workspace) {
    Map<String, Map<String, String>> draft = new LinkedHashMap<>();
    draft.put("Customer", new LinkedHashMap<>(Map.of("name", "string", "creditLevel", "string")));
    draft.put("Order", new LinkedHashMap<>(Map.of("amount", "decimal", "status", "string")));
    return draft;
  }

  /** 给 Workspace 装入种子数据与基线版本。 */
  private void seedWorkspace(String workspace) {
    Map<String, Map<String, String>> draft = initialDraft(workspace);
    draftsByWorkspace.put(workspace, draft);
    publishedByWorkspace.put(workspace, ModelSnapshot.of(draft));
    Map<String, String> content = new LinkedHashMap<>();
    draft.forEach((type, properties) -> content.put(type, properties.toString()));
    registry.register(WorkspaceId.of(workspace), BASELINE_VERSION, content);
  }

}


