package com.example.border.platform.integration.connector;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 一次查询的结果。
 *
 * @param columns 列名，按查询顺序
 * @param rows    行数据，列名 → 值
 */
public record QueryResult(List<String> columns, List<Map<String, Object>> rows) {

  public QueryResult {
    columns = columns == null ? List.of() : List.copyOf(columns);
    rows = rows == null ? List.of() : List.copyOf(rows);
  }

  /** 无结果（非查询语句或空结果集）。 */
  public static QueryResult empty() {
    return new QueryResult(List.of(), List.of());
  }

  /** 影响行数，用于写入语句。 */
  public int affectedRows() {
    return rows.size();
  }

  /** 首行首列，常用于 {@code SELECT count(*)}。 */
  public Optional<Object> firstValue() {
    if (rows.isEmpty() || columns.isEmpty()) {
      return Optional.empty();
    }
    return Optional.ofNullable(rows.get(0).get(columns.get(0)));
  }
}
