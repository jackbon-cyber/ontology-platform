package com.example.border.platform.model.event;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 事件定义与发布记录的存储（内存实现）。
 *
 * <p>按 Workspace 分桶，与模型仓库保持一致，避免跨 Workspace 读取。
 */
public class EventStore {

  /** Workspace → (事件标识 → 定义)。 */
  private final Map<String, Map<String, EventDefinition>> definitions = new LinkedHashMap<>();

  /** Workspace → 发布记录，按时间顺序。 */
  private final Map<String, List<EventPublication>> publications = new LinkedHashMap<>();

  /**
   * 保存事件定义。
   *
   * @param workspace  所属 Workspace
   * @param definition 定义
   * @throws IllegalStateException 同名事件已存在（新建语义）
   */
  public void create(String workspace, EventDefinition definition) {
    Map<String, EventDefinition> table =
        definitions.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
    if (table.containsKey(definition.id())) {
      throw new IllegalStateException("事件已存在: " + definition.id());
    }
    table.put(definition.id(), definition);
  }

  /**
   * 覆盖已有事件定义。
   *
   * @throws IllegalArgumentException 事件不存在
   */
  public void update(String workspace, EventDefinition definition) {
    Map<String, EventDefinition> table = definitions.getOrDefault(workspace, Map.of());
    if (!table.containsKey(definition.id())) {
      throw new IllegalArgumentException("事件不存在: " + definition.id());
    }
    table.put(definition.id(), definition);
  }

  /** 按标识查询。 */
  public Optional<EventDefinition> find(String workspace, String id) {
    return Optional.ofNullable(definitions.getOrDefault(workspace, Map.of()).get(id));
  }

  /** 全部事件定义。 */
  public List<EventDefinition> all(String workspace) {
    return new ArrayList<>(definitions.getOrDefault(workspace, Map.of()).values());
  }

  /**
   * 记录一次事件发布。
   *
   * @throws IllegalArgumentException 事件类型未定义
   */
  public EventPublication publish(String workspace, EventPublication publication) {
    if (find(workspace, publication.eventId()).isEmpty()) {
      throw new IllegalArgumentException("事件未定义: " + publication.eventId());
    }
    publications.computeIfAbsent(workspace, key -> new ArrayList<>()).add(publication);
    return publication;
  }

  /**
   * 查询发布记录。
   *
   * @param eventId 事件标识；为空时返回全部
   */
  public List<EventPublication> publications(String workspace, String eventId) {
    List<EventPublication> all =
        publications.getOrDefault(workspace, List.of());
    if (eventId == null || eventId.isBlank()) {
      return List.copyOf(all);
    }
    return all.stream().filter(item -> item.eventId().equals(eventId)).toList();
  }
}
