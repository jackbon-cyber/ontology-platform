package com.example.border.platform.runtime.query;

import java.util.List;
import java.util.Map;

/**
 * 查询结果。
 *
 * @param objectType 对象类型
 * @param columns    返回的属性名（本体属性名，不是数据库列名）
 * @param rows       行数据
 */
public record QueryResult(String objectType, List<String> columns, List<Map<String, Object>> rows) {

  public QueryResult {
    columns = columns == null ? List.of() : List.copyOf(columns);
    rows = rows == null ? List.of() : List.copyOf(rows);
  }

  /** 行数。 */
  public int size() {
    return rows.size();
  }
}
