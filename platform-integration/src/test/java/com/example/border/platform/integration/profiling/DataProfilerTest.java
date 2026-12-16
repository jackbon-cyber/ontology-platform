package com.example.border.platform.integration.profiling;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Data Profiling 与 Data Quality。
 *
 * <p>规格要求至少覆盖：主键是否存在、字段类型是否匹配、空值、重复、
 * 枚举合法性、映射成功率、同步异常。
 */
class DataProfilerTest {

  @Test
  @DisplayName("统计空值率与重复率")
  void nullAndDuplicateRates() {
    List<Map<String, Object>> rows = List.of(
        Map.of("id", 1, "name", "a"),
        Map.of("id", 2, "name", "a"),
        Map.of("id", 3));

    ProfileReport report = new DataProfiler().profile(rows, "name");

    ColumnProfile profile = report.column("name");
    assertThat(profile.nullCount()).isEqualTo(1);
    assertThat(profile.nullRate()).isCloseTo(1.0 / 3, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(profile.duplicateCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("主键缺失与主键重复都要报出来")
  void primaryKeyChecks() {
    List<Map<String, Object>> rows = List.of(
        Map.of("id", 1),
        Map.of("id", 1),
        Map.of());

    ProfileReport report = new DataProfiler().profile(rows, "id").withPrimaryKey("id");

    assertThat(report.issues()).anySatisfy(issue ->
        assertThat(issue.kind()).isEqualTo(QualityIssueKind.DUPLICATE_PRIMARY_KEY));
    assertThat(report.issues()).anySatisfy(issue ->
        assertThat(issue.kind()).isEqualTo(QualityIssueKind.NULL_PRIMARY_KEY));
  }

  @Test
  @DisplayName("枚举合法性：非法值给出样例")
  void enumLegality() {
    List<Map<String, Object>> rows = List.of(
        Map.of("status", "PAID"),
        Map.of("status", "PAID"),
        Map.of("status", "UNKNOWN"));

    ProfileReport report = new DataProfiler()
        .profile(rows, "status")
        .withAllowedValues("status", List.of("PAID", "UNPAID"));

    QualityIssue issue = report.issues().stream()
        .filter(i -> i.kind() == QualityIssueKind.ILLEGAL_ENUM_VALUE)
        .findFirst().orElseThrow();

    assertThat(issue.detail()).contains("UNKNOWN");
    assertThat(issue.samples()).contains("UNKNOWN");
  }

  @Test
  @DisplayName("类型匹配：声明的类型与实际值不符则报错")
  void typeMismatch() {
    List<Map<String, Object>> rows = List.of(
        Map.of("amount", 100),
        Map.of("amount", "not-a-number"));

    ProfileReport report = new DataProfiler()
        .profile(rows, "amount")
        .withExpectedType("amount", "integer");

    assertThat(report.issues()).anySatisfy(issue ->
        assertThat(issue.kind()).isEqualTo(QualityIssueKind.TYPE_MISMATCH));
  }

  @Test
  @DisplayName("映射成功率：一部分行失败时给出比例")
  void mappingSuccessRate() {
    List<Map<String, Object>> rows = List.of(
        Map.of("k", "1"), Map.of("k", "0"), Map.of("k", "9"));
    List<Map<String, Object>> failures = List.of(Map.of("k", "9"));

    ProfileReport report = new DataProfiler()
        .profile(rows, "k")
        .withMappingFailures("k", failures);

    assertThat(report.column("k").mappingSuccessRate()).isCloseTo(2.0 / 3,
        org.assertj.core.data.Offset.offset(1e-9));
  }

  @Test
  @DisplayName("干净数据不产生任何问题项")
  void cleanDataHasNoIssues() {
    List<Map<String, Object>> rows = List.of(
        Map.of("id", 1, "status", "PAID"),
        Map.of("id", 2, "status", "UNPAID"));

    ProfileReport report = new DataProfiler()
        .profile(rows, "id")
        .withPrimaryKey("id");

    assertThat(report.issues()).isEmpty();
  }

  @Test
  @DisplayName("空数据集不会崩，且报告为空")
  void emptyDataset() {
    ProfileReport report = new DataProfiler().profile(List.of(), "x");

    assertThat(report.rowCount()).isZero();
    assertThat(report.column("x").nullRate()).isZero();
  }

  @Test
  @DisplayName("问题项带上可读摘要，便于直接展示")
  void issueHasReadableSummary() {
    List<Map<String, Object>> rows = List.of(Map.of("id", 1), Map.of("id", 1));

    ProfileReport report = new DataProfiler().profile(rows, "id").withPrimaryKey("id");

    assertThat(report.summary()).contains("1");
  }
}
