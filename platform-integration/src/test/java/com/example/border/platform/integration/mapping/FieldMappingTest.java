package com.example.border.platform.integration.mapping;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 字段级映射与类型转换。
 *
 * <p>规格的三个验收点：
 * 1. {@code '1'/'0' → PAID/UNPAID} 转换正确；
 * 2. 无法识别的值记为映射错误，而不是静默丢弃；
 * 3. 使用默认值时在证据中标注「来源为空，已使用默认值」。
 */
class FieldMappingTest {

  @Test
  @DisplayName("枚举转换：'1'/'0' 映射为 PAID/UNPAID")
  void enumConversion() {
    FieldMapping mapping = FieldMapping.builder("payment_status", "paymentStatus")
        .enumMapping(Map.of("1", "PAID", "0", "UNPAID"))
        .build();

    assertThat(mapping.apply("1").value()).isEqualTo("PAID");
    assertThat(mapping.apply("0").value()).isEqualTo("UNPAID");
  }

  @Test
  @DisplayName("枚举遇到未知值时记为错误，不丢弃也不放行")
  void unknownEnumValueIsAnError() {
    FieldMapping mapping = FieldMapping.builder("payment_status", "paymentStatus")
        .enumMapping(Map.of("1", "PAID", "0", "UNPAID"))
        .build();

    MappingOutcome outcome = mapping.apply("9");

    assertThat(outcome.failed()).isTrue();
    assertThat(outcome.error()).contains("9");
    // 原始值仍在证据里，便于定位是哪一行数据有问题。
    assertThat(outcome.rawValue()).isEqualTo("9");
  }

  @Test
  @DisplayName("来源为空且配置了默认值时，证据标注使用了默认值")
  void defaultIsRecordedInEvidence() {
    FieldMapping mapping = FieldMapping.builder("credit_level", "creditLevel")
        .defaultValue("UNKNOWN")
        .build();

    MappingOutcome outcome = mapping.apply(null);

    assertThat(outcome.value()).isEqualTo("UNKNOWN");
    assertThat(outcome.usedDefault()).isTrue();
    assertThat(outcome.evidence()).contains("来源为空").contains("默认值");
  }

  @Test
  @DisplayName("没有默认值时，空来源映射为空值而不是错误")
  void emptyWithoutDefaultIsNull() {
    FieldMapping mapping = FieldMapping.builder("remark", "remark").build();

    MappingOutcome outcome = mapping.apply(null);

    assertThat(outcome.failed()).isFalse();
    assertThat(outcome.value()).isNull();
    assertThat(outcome.usedDefault()).isFalse();
  }

  @Test
  @DisplayName("类型转换：字符串转整数，非法数字报错")
  void typeConversion() {
    FieldMapping toInt = FieldMapping.builder("qty", "quantity")
        .targetType(MappingTargetType.INTEGER)
        .build();

    assertThat(toInt.apply("42").value()).isEqualTo(42);
    assertThat(toInt.apply("not-a-number").failed()).isTrue();
  }

  @Test
  @DisplayName("类型转换：整数转字符串、字符串转布尔")
  void moreTypeConversions() {
    assertThat(FieldMapping.builder("id", "id")
        .targetType(MappingTargetType.STRING).build().apply(1001).value())
        .isEqualTo("1001");

    assertThat(FieldMapping.builder("paid", "paid")
        .targetType(MappingTargetType.BOOLEAN).build().apply("true").value())
        .isEqualTo(true);
    assertThat(FieldMapping.builder("paid2", "paid2")
        .targetType(MappingTargetType.BOOLEAN).build().apply("0").value())
        .isEqualTo(false);
  }

  @Test
  @DisplayName("清洗规则：去空白、转小写")
  void cleaning() {
    FieldMapping mapping = FieldMapping.builder("code", "code")
        .trim()
        .lowerCase()
        .build();

    assertThat(mapping.apply("  AB-1  ").value()).isEqualTo("ab-1");
  }

  @Test
  @DisplayName("自定义转换规则可插拔")
  void customTransform() {
    FieldMapping mapping = FieldMapping.builder("phone", "phone")
        .transform(value -> value == null ? null : value.toString().replace("-", ""))
        .build();

    assertThat(mapping.apply("138-0000-0000").value()).isEqualTo("13800000000");
  }

  @Test
  @DisplayName("自定义规则抛异常时收敛为映射错误，而不是让整批任务崩掉")
  void customTransformFailureIsCaptured() {
    FieldMapping mapping = FieldMapping.builder("x", "x")
        .transform(value -> {
          throw new IllegalStateException("boom");
        })
        .build();

    MappingOutcome outcome = mapping.apply("v");

    assertThat(outcome.failed()).isTrue();
    assertThat(outcome.error()).contains("boom");
  }

  @Test
  @DisplayName("主键字段被标记，映射结果可识别")
  void primaryKeyFlag() {
    FieldMapping mapping = FieldMapping.builder("customer_id", "customerId")
        .primaryKey()
        .build();

    assertThat(mapping.primaryKey()).isTrue();
    assertThat(FieldMapping.builder("name", "name").build().primaryKey()).isFalse();
  }

  @Test
  @DisplayName("整行映射：一条坏字段不吞掉其他字段")
  void rowMappingKeepsGoodFields() {
    RowMapping rowMapping = new RowMapping(List.of(
        FieldMapping.builder("payment_status", "paymentStatus")
            .enumMapping(Map.of("1", "PAID")).build(),
        FieldMapping.builder("amount", "amount")
            .targetType(MappingTargetType.INTEGER).build()));

    RowMappingOutcome outcome =
        rowMapping.apply(Map.of("payment_status", "1", "amount", "100"));

    assertThat(outcome.errors()).isEmpty();
    assertThat(outcome.values()).containsEntry("paymentStatus", "PAID");
    assertThat(outcome.values()).containsEntry("amount", 100);
  }

  @Test
  @DisplayName("整行映射：坏字段进错误清单，好字段照常产出")
  void rowMappingSeparatesErrors() {
    RowMapping rowMapping = new RowMapping(List.of(
        FieldMapping.builder("payment_status", "paymentStatus")
            .enumMapping(Map.of("1", "PAID")).build(),
        FieldMapping.builder("amount", "amount")
            .targetType(MappingTargetType.INTEGER).build()));

    RowMappingOutcome outcome =
        rowMapping.apply(Map.of("payment_status", "9", "amount", "100"));

    assertThat(outcome.values()).containsEntry("amount", 100);
    assertThat(outcome.values()).doesNotContainKey("paymentStatus");
    assertThat(outcome.errors()).hasSize(1);
    assertThat(outcome.errors().get(0).targetField()).isEqualTo("paymentStatus");
  }
}
