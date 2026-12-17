package com.example.border.platform.app;

import com.example.border.platform.model.event.EventDefinition;
import com.example.border.platform.model.event.EventPublication;
import com.example.border.platform.model.event.EventStore;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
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
 * 事件定义与发布的 REST 端点。
 *
 * <p>事件是本体的五要素之一。这里只负责协议适配与存在性校验，
 * 存储与不可变性由 {@link EventStore} 与 {@link EventDefinition} 保证。
 */
@RestController
@RequestMapping("/api/model")
public class EventApiController {

  /** 默认 Workspace。 */
  static final String DEFAULT_WORKSPACE = ModelApiController.DEFAULT_WORKSPACE;

  private final EventStore events = new EventStore();

  /** 对象类型来源，用于校验触发对象类型确实存在。 */
  private final ModelApiController models;

  public EventApiController(ModelApiController models) {
    this.models = models;
  }

  /**
   * 列出事件定义。
   *
   * @param workspace Workspace 标识
   * @return 事件定义列表
   */
  @GetMapping("/events")
  public List<EventDefinition> listEvents(
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return events.all(workspace);
  }

  /**
   * 查看事件定义。
   *
   * @param id        事件标识
   * @param workspace Workspace 标识
   * @return 事件定义
   */
  @GetMapping("/events/{id}")
  public EventDefinition getEvent(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return events.find(workspace, id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "事件不存在"));
  }

  /**
   * 创建事件定义。
   *
   * @param body      事件字段
   * @param workspace Workspace 标识
   * @return 已保存的定义
   */
  @PostMapping("/events")
  public EventDefinition createEvent(
      @RequestBody final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    EventDefinition definition = toDefinition(body, workspace);
    try {
      events.create(workspace, definition);
    } catch (IllegalStateException exception) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, exception.getMessage());
    }
    return definition;
  }

  /**
   * 修改事件载荷字段（合并语义：只增改，不删除未提及的字段）。
   *
   * @param id        事件标识
   * @param body      新增或修改的字段
   * @param workspace Workspace 标识
   * @return 更新后的定义
   */
  @PutMapping("/events/{id}/payload")
  public EventDefinition updatePayload(
      @PathVariable("id") String id,
      @RequestBody final Map<String, String> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    EventDefinition existing = events.find(workspace, id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "事件不存在"));
    Map<String, String> merged = new LinkedHashMap<>(existing.payloadSchema());
    merged.putAll(body);
    EventDefinition updated = existing.withPayloadSchema(merged);
    events.update(workspace, updated);
    return updated;
  }

  /**
   * 发布一次事件。
   *
   * @param id        事件标识
   * @param body      载荷
   * @param workspace Workspace 标识
   * @return 发布记录
   */
  @PostMapping("/events/{id}/publish")
  public EventPublication publishEvent(
      @PathVariable("id") String id,
      @RequestBody(required = false) final Map<String, Object> body,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    if (events.find(workspace, id).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "事件未定义: " + id);
    }
    return events.publish(workspace,
        new EventPublication(id, body == null ? Map.of() : body, Instant.now()));
  }

  /**
   * 查询发布记录。
   *
   * @param id        事件标识
   * @param workspace Workspace 标识
   * @return 发布记录列表
   */
  @GetMapping("/events/{id}/publications")
  public List<EventPublication> listPublications(
      @PathVariable("id") String id,
      @RequestParam(name = "workspace", required = false, defaultValue = DEFAULT_WORKSPACE) final String workspace) {
    return events.publications(workspace, id);
  }

  /** 把请求体转成定义，并校验触发对象类型存在。 */
  private EventDefinition toDefinition(Map<String, Object> body, String workspace) {
    String trigger = body.get("triggerObjectType") == null
        ? null : String.valueOf(body.get("triggerObjectType"));
    if (trigger != null && !models.draft(workspace).containsKey(trigger)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "对象类型不存在: " + trigger);
    }
    Map<String, String> schema = new LinkedHashMap<>();
    if (body.get("payloadSchema") instanceof Map<?, ?> map) {
      map.forEach((key, value) -> schema.put(String.valueOf(key), String.valueOf(value)));
    }
    try {
      return new EventDefinition(
          body.get("id") == null ? null : String.valueOf(body.get("id")),
          body.get("name") == null ? null : String.valueOf(body.get("name")),
          trigger,
          schema);
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage());
    }
  }
}
