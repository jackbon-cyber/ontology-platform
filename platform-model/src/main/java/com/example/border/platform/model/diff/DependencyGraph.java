package com.example.border.platform.model.diff;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 属性 → 依赖方的图。
 *
 * <p>键是属性全名（{@code Customer.credit_level}），值是引用它的 Agent、
 * Action、Rule、Mapping、Query。发布前据此回答「这次改动会牵动谁」。
 */
public class DependencyGraph {

  private final Map<String, List<Dependent>> dependentsByProperty = new LinkedHashMap<>();

  /**
   * 登记一条依赖。
   *
   * @param propertyPath 属性全名
   * @param kind         依赖方种类
   * @param name         依赖方名称
   * @return this，便于链式构造
   */
  public DependencyGraph add(String propertyPath, DependencyKind kind, String name) {
    dependentsByProperty
        .computeIfAbsent(propertyPath, key -> new ArrayList<>())
        .add(new Dependent(kind, name));
    return this;
  }

  /** 某属性的全部依赖方，按登记顺序。 */
  public List<Dependent> dependentsOf(String propertyPath) {
    return List.copyOf(dependentsByProperty.getOrDefault(propertyPath, List.of()));
  }

  /** 已知的全部属性全名。 */
  public List<String> trackedProperties() {
    return List.copyOf(dependentsByProperty.keySet());
  }
}
