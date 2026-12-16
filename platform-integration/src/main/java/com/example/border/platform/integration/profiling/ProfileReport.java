package com.example.border.platform.integration.profiling;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 剖析报告，同时提供统计与问题清单。
 *
 * <p>统计回答「数据长什么样」（空值率、重复率、映射成功率），
 * 问题清单回答「能不能用」。检查项通过链式方法逐步追加，
 * 每一步返回新实例，因此组合顺序自由且互不影响。
 *
 * <p>报告保留各字段的非空取值，供后续检查（枚举合法性、类型匹配）复用，
 * 避免调用方再传一遍原始数据。
 *
 * @param rowCount 行数
 * @param columns  字段剖析结果
 * @param issues   问题清单
 * @param values   字段名 → 非空取值（原始顺序）
 */
public record ProfileReport(
    int rowCount,
    Map<String, ColumnProfile> columns,
    List<QualityIssue> issues,
    Map<String, List<Object>> values) {

  /** 每个问题最多展示的样例数。 */
  private static final int MAX_SAMPLES = 5;

  public ProfileReport {
    columns = columns == null ? Map.of() : Map.copyOf(columns);
    issues = issues == null ? List.of() : List.copyOf(issues);
    values = values == null ? Map.of() : Map.copyOf(values);
  }

  /** 空报告，用于无数据场景。 */
  public static ProfileReport empty() {
    return new ProfileReport(0, Map.of(), List.of(), Map.of());
  }

  /** 取某字段的剖析结果；缺失时返回全零结果而不是 null。 */
  public ColumnProfile column(String column) {
    return columns.getOrDefault(column, new ColumnProfile(column, 0, 0, 0, 0, 0));
  }

  /**
   * 追加主键检查：非空性与唯一性。
   *
   * @param column 主键字段
   * @return 新报告
   */
  public ProfileReport withPrimaryKey(String column) {
    ColumnProfile profile = column(column);
    ProfileReport result = this;
    if (profile.nullCount() > 0) {
      result = result.withIssue(new QualityIssue(
          QualityIssueKind.NULL_PRIMARY_KEY, column, "主键存在空值", List.of(), profile.nullCount()));
    }
    if (profile.duplicateCount() > 0) {
      List<String> samples = duplicateSamples(column);
      result = result.withIssue(new QualityIssue(
          QualityIssueKind.DUPLICATE_PRIMARY_KEY, column, "主键重复", samples,
          profile.duplicateCount()));
    }
    return result;
  }

  /**
   * 追加枚举合法性检查。
   *
   * @param column  字段
   * @param allowed 允许的取值
   * @return 新报告
   */
  public ProfileReport withAllowedValues(String column, List<String> allowed) {
    List<String> illegal = new ArrayList<>();
    for (Object value : values.getOrDefault(column, List.of())) {
      if (!allowed.contains(String.valueOf(value))) {
        illegal.add(String.valueOf(value));
      }
    }
    if (illegal.isEmpty()) {
      return this;
    }
    List<String> sampleValues = illegal.stream().distinct().limit(MAX_SAMPLES).toList();
    return withIssue(new QualityIssue(
        QualityIssueKind.ILLEGAL_ENUM_VALUE, column,
        "枚举取值非法（允许 " + allowed + "）：" + sampleValues,
        sampleValues,
        illegal.size()));
  }

  /**
   * 追加类型匹配检查。
   *
   * @param column       字段
   * @param expectedType 期望的类型名
   * @return 新报告
   */
  public ProfileReport withExpectedType(String column, String expectedType) {
    List<String> mismatched = new ArrayList<>();
    for (Object value : values.getOrDefault(column, List.of())) {
      if (!matchesType(value, expectedType)) {
        mismatched.add(String.valueOf(value));
      }
    }
    if (mismatched.isEmpty()) {
      return this;
    }
    return withIssue(new QualityIssue(
        QualityIssueKind.TYPE_MISMATCH, column,
        "类型与声明不符（期望 " + expectedType + "）",
        mismatched.stream().distinct().limit(MAX_SAMPLES).toList(),
        mismatched.size()));
  }

  /**
   * 追加映射失败记录，并更新该字段的映射成功率。
   *
   * @param column   字段
   * @param failures 失败的行
   * @return 新报告
   */
  public ProfileReport withMappingFailures(String column, List<Map<String, Object>> failures) {
    ColumnProfile profile = column(column);
    int failureCount = failures == null ? 0 : failures.size();
    Map<String, ColumnProfile> updatedColumns = new LinkedHashMap<>(columns);
    updatedColumns.put(column, new ColumnProfile(
        column, profile.totalCount(), profile.nullCount(), profile.distinctCount(),
        profile.duplicateCount(), failureCount));
    ProfileReport result =
        new ProfileReport(rowCount, updatedColumns, issues, values);
    if (failureCount == 0) {
      return result;
    }
    return result.withIssue(new QualityIssue(
        QualityIssueKind.MAPPING_FAILURE, column, "映射失败",
        failures.stream().limit(MAX_SAMPLES).map(String::valueOf).toList(),
        failureCount));
  }

  /** 是否存在阻断性问题（主键或类型类问题）。 */
  public boolean hasBlockingIssues() {
    return issues.stream().anyMatch(issue -> isBlocking(issue.kind()));
  }

  /** 可读摘要。 */
  public String summary() {
    if (issues.isEmpty()) {
      return "未发现数据质量问题（" + rowCount + " 行）";
    }
    long blocking = issues.stream().filter(issue -> isBlocking(issue.kind())).count();
    return "发现 " + issues.size() + " 类数据质量问题，其中阻断性 " + blocking + " 项（"
        + rowCount + " 行）";
  }

  private static boolean isBlocking(QualityIssueKind kind) {
    return kind == QualityIssueKind.NULL_PRIMARY_KEY
        || kind == QualityIssueKind.DUPLICATE_PRIMARY_KEY
        || kind == QualityIssueKind.TYPE_MISMATCH;
  }

  private List<String> duplicateSamples(String column) {
    List<String> seen = new ArrayList<>();
    List<String> duplicates = new ArrayList<>();
    for (Object value : values.getOrDefault(column, List.of())) {
      String text = String.valueOf(value);
      if (seen.contains(text)) {
        if (!duplicates.contains(text)) {
          duplicates.add(text);
        }
      } else {
        seen.add(text);
      }
    }
    return duplicates.stream().limit(MAX_SAMPLES).toList();
  }

  private static boolean matchesType(Object value, String expectedType) {
    return switch (expectedType) {
      case "string" -> value instanceof CharSequence;
      case "integer" -> value instanceof Integer || value instanceof Long;
      case "decimal" -> value instanceof Number;
      case "boolean" -> value instanceof Boolean;
      case "datetime" -> value instanceof java.time.temporal.Temporal
          || value instanceof java.util.Date;
      default -> true;
    };
  }

  /** 追加一条问题。 */
  ProfileReport withIssue(QualityIssue issue) {
    List<QualityIssue> copy = new ArrayList<>(issues);
    copy.add(issue);
    return new ProfileReport(rowCount, columns, copy, values);
  }
}
