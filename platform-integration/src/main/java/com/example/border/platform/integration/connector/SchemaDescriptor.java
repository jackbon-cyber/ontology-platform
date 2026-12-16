package com.example.border.platform.integration.connector;

import java.util.List;
import java.util.Optional;

/**
 * 一个 schema 的结构。
 *
 * @param name    schema 名
 * @param tables  表描述
 */
public record SchemaDescriptor(String name, List<TableDescriptor> tables) {

  public SchemaDescriptor {
    tables = tables == null ? List.of() : List.copyOf(tables);
  }

  /** 按名称查找表，大小写不敏感（各数据库对标识符大小写处理不一致）。 */
  public Optional<TableDescriptor> findTable(String tableName) {
    if (tableName == null) {
      return Optional.empty();
    }
    return tables.stream()
        .filter(table -> table.name().equalsIgnoreCase(tableName))
        .findFirst();
  }
}
