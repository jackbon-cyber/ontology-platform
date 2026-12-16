package com.example.border.platform.integration.mapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * 单个字段的映射规则。
 *
 * <p>处理顺序是固定的，且顺序本身就是约定：
 * 清洗 → 枚举 → 类型转换 → 自定义规则 → 默认值。
 * 先清洗再查枚举，是因为源系统的 {@code ' 1 '} 与 {@code '1'} 应是同一个值；
 * 默认值放最后，是因为只有前面都拿不到值时才该兜底。
 */
public final class FieldMapping {

  /** 支持的日期时间格式，按顺序尝试。 */
  private static final DateTimeFormatter[] DATETIME_FORMATS = {
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
      DateTimeFormatter.ISO_LOCAL_DATE_TIME,
      DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
  };

  private final String sourceField;
  private final String targetField;
  private final Map<String, String> enumMapping;
  private final Object defaultValue;
  private final MappingTargetType targetType;
  private final boolean trim;
  private final boolean lowerCase;
  private final Function<Object, Object> transform;
  private final boolean primaryKey;

  private FieldMapping(Builder builder) {
    this.sourceField = builder.sourceField;
    this.targetField = builder.targetField;
    this.enumMapping = Map.copyOf(builder.enumMapping);
    this.defaultValue = builder.defaultValue;
    this.targetType = builder.targetType;
    this.trim = builder.trim;
    this.lowerCase = builder.lowerCase;
    this.transform = builder.transform;
    this.primaryKey = builder.primaryKey;
  }

  public static Builder builder(String sourceField, String targetField) {
    return new Builder(sourceField, targetField);
  }

  public String sourceField() {
    return sourceField;
  }

  public String targetField() {
    return targetField;
  }

  public boolean primaryKey() {
    return primaryKey;
  }

  /**
   * 应用映射。
   *
   * @param raw 原始值
   * @return 映射结果，永不返回 null
   */
  public MappingOutcome apply(Object raw) {
    Object value = raw;

    if (value != null && trim) {
      value = value.toString().trim();
    }
    if (value != null && lowerCase) {
      value = value.toString().toLowerCase(java.util.Locale.ROOT);
    }

    if (value == null || "".equals(value)) {
      if (defaultValue != null) {
        return MappingOutcome.defaulted(defaultValue, raw);
      }
      return MappingOutcome.success(null, raw, null);
    }

    if (!enumMapping.isEmpty()) {
      String mapped = enumMapping.get(value.toString());
      if (mapped == null) {
        return MappingOutcome.failure(raw, "无法识别的枚举值: " + value);
      }
      value = mapped;
    }

    try {
      value = convert(value, targetType);
    } catch (RuntimeException e) {
      return MappingOutcome.failure(raw, "类型转换失败(" + targetType + "): " + e.getMessage());
    }

    if (transform != null) {
      try {
        value = transform.apply(value);
      } catch (RuntimeException e) {
        return MappingOutcome.failure(raw, "自定义规则失败: " + e.getMessage());
      }
    }

    if (value == null && defaultValue != null) {
      return MappingOutcome.defaulted(defaultValue, raw);
    }
    return MappingOutcome.success(value, raw, null);
  }

  private Object convert(Object value, MappingTargetType type) {
    return switch (type) {
      case AUTO -> value;
      case STRING -> value.toString();
      case INTEGER -> value instanceof Integer i ? i : Integer.valueOf(value.toString().trim());
      case LONG -> value instanceof Long l ? l : Long.valueOf(value.toString().trim());
      case DECIMAL -> value instanceof BigDecimal d ? d : new BigDecimal(value.toString().trim());
      case BOOLEAN -> toBoolean(value);
      case DATETIME -> toDateTime(value.toString().trim());
    };
  }

  /** 兼容多种来源的布尔表示：{@code true/false}、{@code 1/0}、{@code Y/N}。 */
  private Boolean toBoolean(Object value) {
    if (value instanceof Boolean b) {
      return b;
    }
    String text = value.toString().trim().toLowerCase(java.util.Locale.ROOT);
    return switch (text) {
      case "true", "1", "y", "yes" -> true;
      case "false", "0", "n", "no" -> false;
      default -> throw new IllegalArgumentException("无法解析为布尔值: " + value);
    };
  }

  private LocalDateTime toDateTime(String text) {
    for (DateTimeFormatter format : DATETIME_FORMATS) {
      try {
        return LocalDateTime.parse(text, format);
      } catch (DateTimeParseException ignored) {
        // 试下一种格式。
      }
    }
    try {
      return LocalDate.parse(text).atStartOfDay();
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("无法解析为日期时间: " + text);
    }
  }

  /** 字段映射的构造器。 */
  public static final class Builder {
    private final String sourceField;
    private final String targetField;
    private final Map<String, String> enumMapping = new LinkedHashMap<>();
    private Object defaultValue;
    private MappingTargetType targetType = MappingTargetType.AUTO;
    private boolean trim;
    private boolean lowerCase;
    private Function<Object, Object> transform;
    private boolean primaryKey;

    private Builder(String sourceField, String targetField) {
      if (sourceField == null || sourceField.isBlank()) {
        throw new IllegalArgumentException("源字段名不能为空");
      }
      if (targetField == null || targetField.isBlank()) {
        throw new IllegalArgumentException("目标字段名不能为空");
      }
      this.sourceField = sourceField;
      this.targetField = targetField;
    }

    /** 枚举转换表：源值 → 目标值。 */
    public Builder enumMapping(Map<String, String> mapping) {
      if (mapping != null) {
        this.enumMapping.putAll(mapping);
      }
      return this;
    }

    /** 来源为空时使用的默认值。 */
    public Builder defaultValue(Object defaultValue) {
      this.defaultValue = defaultValue;
      return this;
    }

    /** 目标类型。 */
    public Builder targetType(MappingTargetType targetType) {
      if (targetType != null) {
        this.targetType = targetType;
      }
      return this;
    }

    /** 去掉首尾空白。 */
    public Builder trim() {
      this.trim = true;
      return this;
    }

    /** 转小写。 */
    public Builder lowerCase() {
      this.lowerCase = true;
      return this;
    }

    /** 自定义转换规则。 */
    public Builder transform(Function<Object, Object> transform) {
      this.transform = transform;
      return this;
    }

    /** 标记为主键字段。 */
    public Builder primaryKey() {
      this.primaryKey = true;
      return this;
    }

    public FieldMapping build() {
      return new FieldMapping(this);
    }
  }
}
