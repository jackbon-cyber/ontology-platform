package com.example.border.platform.integration.profiling;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 数据剖析：在配置映射之后、正式同步之前回答「这批数据能不能用」。
 *
 * <p>先 {@link #profile} 得到统计，再用 {@link ProfileReport} 的链式方法
 * 追加主键、枚举、类型、映射成功率等检查项。
 */
public class DataProfiler {

  /**
   * 剖析若干字段。
   *
   * @param rows    数据行
   * @param columns 需要剖析的字段
   * @return 初始报告（仅统计，无问题项）
   */
  public ProfileReport profile(List<Map<String, Object>> rows, String... columns) {
    List<Map<String, Object>> safeRows = rows == null ? List.of() : rows;
    Map<String, ColumnProfile> profiles = new LinkedHashMap<>();
    Map<String, List<Object>> values = new LinkedHashMap<>();
    for (String column : columns) {
      profiles.put(column, computeColumn(column, safeRows));
      values.put(column, nonNullValues(column, safeRows));
    }
    return new ProfileReport(safeRows.size(), profiles, List.of(), values);
  }

  private ColumnProfile computeColumn(String column, List<Map<String, Object>> rows) {
    int nullCount = 0;
    int duplicates = 0;
    Set<Object> seen = new LinkedHashSet<>();
    Set<Object> distinct = new LinkedHashSet<>();
    for (Map<String, Object> row : rows) {
      Object value = row.get(column);
      if (value == null) {
        nullCount++;
        continue;
      }
      distinct.add(value);
      if (!seen.add(value)) {
        duplicates++;
      }
    }
    return new ColumnProfile(column, rows.size(), nullCount, distinct.size(), duplicates, 0);
  }

  private List<Object> nonNullValues(String column, List<Map<String, Object>> rows) {
    List<Object> result = new ArrayList<>();
    for (Map<String, Object> row : rows) {
      Object value = row.get(column);
      if (value != null) {
        result.add(value);
      }
    }
    return result;
  }
}
