package com.example.border.platform.integration.connector;

import java.util.List;

/**
 * 表描述。
 *
 * @param name    表名
 * @param columns 列描述
 */
public record TableDescriptor(String name, List<ColumnDescriptor> columns) {

  public TableDescriptor {
    columns = columns == null ? List.of() : List.copyOf(columns);
  }
}
