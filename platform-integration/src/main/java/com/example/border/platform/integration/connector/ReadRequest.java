package com.example.border.platform.integration.connector;

import java.util.List;

/**
 * 读数据的请求。
 *
 * @param table   表名
 * @param columns 需要的列；为空表示全部
 * @param limit   最大行数
 * @param offset  起始偏移
 */
public record ReadRequest(String table, List<String> columns, int limit, int offset) {

  public ReadRequest {
    if (table == null || table.isBlank()) {
      throw new IllegalArgumentException("表名不能为空");
    }
    if (limit < 0 || offset < 0) {
      throw new IllegalArgumentException("limit 与 offset 不能为负");
    }
    columns = columns == null ? List.of() : List.copyOf(columns);
  }

  /** 全表读取，带行数上限。 */
  public static ReadRequest of(String table, int limit) {
    return new ReadRequest(table, List.of(), limit, 0);
  }
}
