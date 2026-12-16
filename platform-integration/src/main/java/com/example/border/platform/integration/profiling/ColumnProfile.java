package com.example.border.platform.integration.profiling;

/**
 * 单个字段的剖析结果。
 *
 * @param column             字段名
 * @param totalCount         总行数
 * @param nullCount          空值行数
 * @param distinctCount      不同取值数
 * @param duplicateCount     重复取值行数（同一值第二次及以后）
 * @param mappingFailures    映射失败行数
 */
public record ColumnProfile(
    String column,
    int totalCount,
    int nullCount,
    int distinctCount,
    int duplicateCount,
    int mappingFailures) {

  /** 空值率。 */
  public double nullRate() {
    return totalCount == 0 ? 0.0 : (double) nullCount / totalCount;
  }

  /** 映射成功率。 */
  public double mappingSuccessRate() {
    return totalCount == 0 ? 1.0 : (double) (totalCount - mappingFailures) / totalCount;
  }

  /** 取值唯一率，用于判断是否可作为主键。 */
  public double uniquenessRate() {
    return totalCount == 0 ? 1.0 : (double) distinctCount / totalCount;
  }
}
