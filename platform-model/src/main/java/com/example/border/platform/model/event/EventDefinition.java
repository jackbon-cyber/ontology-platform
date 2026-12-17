package com.example.border.platform.model.event;

import java.util.Map;

/**
 * 一个事件类型的定义。
 *
 * <p>本体的五要素之一是事件：业务世界里「发生了什么」。它与动作的区别在于，
 * 动作是被请求执行的操作，事件是已经发生的事实，需要被记录并可被订阅。
 *
 * @param id                稳定标识，如 {@code order_paid}
 * @param name              显示名
 * @param triggerObjectType 触发事件的对象类型
 * @param payloadSchema     载荷字段定义（字段名 → 类型）
 */
public record EventDefinition(
    String id,
    String name,
    String triggerObjectType,
    Map<String, String> payloadSchema) {

  public EventDefinition {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("事件标识不能为空");
    }
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("事件名称不能为空");
    }
    if (triggerObjectType == null || triggerObjectType.isBlank()) {
      throw new IllegalArgumentException("触发对象类型不能为空");
    }
    payloadSchema = payloadSchema == null ? Map.of() : Map.copyOf(payloadSchema);
  }

  /**
   * 返回替换了载荷 Schema 的新定义。
   *
   * <p>记录不可变，编辑必须产生新对象，避免共享引用被就地改动。
   *
   * @param schema 新的载荷 Schema
   * @return 新定义
   */
  public EventDefinition withPayloadSchema(Map<String, String> schema) {
    return new EventDefinition(id, name, triggerObjectType, schema);
  }
}
