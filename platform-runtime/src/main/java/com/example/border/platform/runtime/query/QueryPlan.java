package com.example.border.platform.runtime.query;

import java.util.List;

/**
 * 查询计划：执行前就已确定的「要做什么」，可被审计与解释。
 *
 * @param objectType          对象类型
 * @param projectedProperties 要返回的属性
 * @param filters             过滤条件的可读描述
 * @param orderBy             排序字段
 * @param descending          是否倒序
 * @param limit               行数上限
 */
public record QueryPlan(
    String objectType,
    List<String> projectedProperties,
    List<String> filters,
    String orderBy,
    boolean descending,
    int limit) {

  public QueryPlan {
    projectedProperties = projectedProperties == null ? List.of() : List.copyOf(projectedProperties);
    filters = filters == null ? List.of() : List.copyOf(filters);
  }
}
