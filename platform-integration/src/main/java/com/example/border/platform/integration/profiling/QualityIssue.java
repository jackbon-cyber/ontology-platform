package com.example.border.platform.integration.profiling;

import java.util.List;

/**
 * 一条数据质量问题。
 *
 * @param kind    问题种类
 * @param column  相关字段；全局问题为 null
 * @param detail  说明
 * @param samples 样例值，便于直接定位脏数据
 * @param count   受影响行数
 */
public record QualityIssue(
    QualityIssueKind kind, String column, String detail, List<String> samples, int count) {

  public QualityIssue {
    samples = samples == null ? List.of() : List.copyOf(samples);
  }

  /** 可读摘要，如 {@code DUPLICATE_PRIMARY_KEY(id): 主键重复 2 行，样例 [1]}。 */
  public String summary() {
    return kind + (column == null ? "" : "(" + column + ")")
        + ": " + detail + " " + count + " 行"
        + (samples.isEmpty() ? "" : "，样例 " + samples);
  }
}
