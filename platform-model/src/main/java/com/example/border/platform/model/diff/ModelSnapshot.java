package com.example.border.platform.model.diff;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 某个时刻的模型快照，用于版本间比较。
 *
 * <p>结构是「对象类型 → 属性名 → 属性类型」。刻意保持扁平：
 * 差异分析关心的是属性级别的变化，更复杂的嵌套结构可以后续在此之上展开。
 *
 * @param types 对象类型 → (属性名 → 属性类型)
 */
public record ModelSnapshot(Map<String, Map<String, String>> types) {

  public ModelSnapshot {
    Map<String, Map<String, String>> copy = new TreeMap<>();
    if (types != null) {
      types.forEach((type, properties) ->
          copy.put(type, properties == null ? Map.of() : new TreeMap<>(properties)));
    }
    types = java.util.Collections.unmodifiableMap(copy);
  }

  public static ModelSnapshot of(Map<String, Map<String, String>> types) {
    return new ModelSnapshot(types);
  }

  /** 全部对象类型名。 */
  public Set<String> objectTypes() {
    return types.keySet();
  }

  /** 某类型的属性表；类型不存在返回空表。 */
  public Map<String, String> properties(String objectType) {
    return types.getOrDefault(objectType, Map.of());
  }

  /** 某属性的类型；不存在返回 null。 */
  public String propertyType(String objectType, String property) {
    return properties(objectType).get(property);
  }

  /** 浅拷贝并覆盖一个属性，便于测试与增量更新。 */
  public ModelSnapshot withProperty(String objectType, String property, String propertyType) {
    Map<String, Map<String, String>> copy = new LinkedHashMap<>();
    types.forEach((type, properties) -> copy.put(type, new LinkedHashMap<>(properties)));
    copy.computeIfAbsent(objectType, key -> new LinkedHashMap<>()).put(property, propertyType);
    return new ModelSnapshot(copy);
  }
}
