package com.example.border.platform.runtime.query;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 查询期用到的本体元数据（对象类型 → 属性名 → 类型）。
 *
 * <p>只暴露「有哪些类型、哪些属性」，不暴露存储细节。执行器据此在
 * 访问数据源之前完成校验，这是规格验收点「非法属性在访问数据源前被拒绝」的前提。
 */
public class OntologyMetadata {

  private final Map<String, Map<String, String>> propertiesByType = new LinkedHashMap<>();

  /**
   * 登记一个对象类型及其属性。
   *
   * @param objectType 对象类型名
   * @param properties 属性名 → 类型名
   */
  public void registerObjectType(String objectType, Map<String, String> properties) {
    propertiesByType.put(objectType, new LinkedHashMap<>(properties));
  }

  /** 是否存在该对象类型。 */
  public boolean hasObjectType(String objectType) {
    return propertiesByType.containsKey(objectType);
  }

  /** 全部对象类型名。 */
  public Set<String> objectTypes() {
    return propertiesByType.keySet();
  }

  /** 某类型的属性名集合；类型不存在返回空。 */
  public Set<String> properties(String objectType) {
    return propertiesByType.getOrDefault(objectType, Map.of()).keySet();
  }

  /** 某属性的类型；不存在返回 null。 */
  public String propertyType(String objectType, String property) {
    return propertiesByType.getOrDefault(objectType, Map.of()).get(property);
  }

  /** 是否声明了该属性。 */
  public boolean hasProperty(String objectType, String property) {
    return properties(objectType).contains(property);
  }
}
