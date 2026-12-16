package com.example.border.platform.integration.mapping;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一组字段映射，作用于整行数据。
 *
 * <p>逐字段独立执行，失败互不影响：这样一次同步运行结束时，
 * 既能拿到可入库的行，也能拿到可定位的错误清单。
 */
public final class RowMapping {

  private final List<FieldMapping> fieldMappings;

  public RowMapping(List<FieldMapping> fieldMappings) {
    if (fieldMappings == null || fieldMappings.isEmpty()) {
      throw new IllegalArgumentException("至少需要一个字段映射");
    }
    this.fieldMappings = List.copyOf(fieldMappings);
  }

  /** 字段映射列表。 */
  public List<FieldMapping> fieldMappings() {
    return fieldMappings;
  }

  /** 主键字段的目标名，按声明顺序。 */
  public List<String> primaryKeyFields() {
    return fieldMappings.stream()
        .filter(FieldMapping::primaryKey)
        .map(FieldMapping::targetField)
        .toList();
  }

  /**
   * 映射一行。
   *
   * @param row 源数据，列名 → 值
   * @return 成功字段与错误清单
   */
  public RowMappingOutcome apply(Map<String, Object> row) {
    Map<String, Object> values = new LinkedHashMap<>();
    List<MappingError> errors = new ArrayList<>();
    Map<String, Object> source = row == null ? Map.of() : row;
    for (FieldMapping mapping : fieldMappings) {
      MappingOutcome outcome = mapping.apply(source.get(mapping.sourceField()));
      if (outcome.failed()) {
        errors.add(new MappingError(
            mapping.sourceField(), mapping.targetField(), outcome.rawValue(), outcome.error()));
      } else if (outcome.value() != null) {
        values.put(mapping.targetField(), outcome.value());
      }
    }
    return new RowMappingOutcome(values, errors);
  }
}
