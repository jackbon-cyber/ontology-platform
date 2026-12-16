package com.example.border.platform.runtime.instance;

import java.util.Map;

/**
 * 一个对象实例（数据），区别于 {@code ObjectType}（定义）。
 *
 * <p>规格要求定义与数据分离存储，因此实例只携带「类型名 + 属性值」，
 * 不知道模型长什么样；新增可选属性不需要迁移已有实例。
 *
 * @param id         实例 id（Workspace 内唯一）
 * @param objectType 所属对象类型名
 * @param properties 属性值，不可变
 * @param version    版本号，每次保存递增
 */
public record ObjectInstance(
    String id, String objectType, Map<String, Object> properties, int version) {

  public ObjectInstance {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("实例 id 不能为空");
    }
    if (objectType == null || objectType.isBlank()) {
      throw new IllegalArgumentException("对象类型不能为空");
    }
    // 深拷贝冻结：调用方之后改动自己的 Map 不应影响已存储的数据。
    properties = properties == null ? Map.of() : Map.copyOf(properties);
  }

  /** 取属性值，缺失返回 null（新属性对旧实例即为此情形）。 */
  public Object get(String property) {
    return properties.get(property);
  }

  /** 是否含有某属性（值为 null 也算缺失）。 */
  public boolean has(String property) {
    return properties.get(property) != null;
  }
}
