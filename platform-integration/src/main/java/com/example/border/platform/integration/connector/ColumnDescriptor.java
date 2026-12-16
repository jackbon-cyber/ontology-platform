package com.example.border.platform.integration.connector;

/**
 * 列描述。
 *
 * @param name       列名
 * @param jdbcType   JDBC 类型码
 * @param typeName   数据库类型名
 * @param nullable   是否可空
 * @param primaryKey 是否主键
 */
public record ColumnDescriptor(
    String name, int jdbcType, String typeName, boolean nullable, boolean primaryKey) {
}
