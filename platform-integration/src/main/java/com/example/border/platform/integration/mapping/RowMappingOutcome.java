package com.example.border.platform.integration.mapping;

import java.util.List;
import java.util.Map;

/**
 * 一整行的映射结果。
 *
 * <p>好字段照常产出、坏字段单独进 {@code errors}：一条脏数据不应该让整行丢掉，
 * 也不应该让整批同步任务直接崩掉。
 *
 * @param values 成功映射的目标字段
 * @param errors 失败的字段
 */
public record RowMappingOutcome(Map<String, Object> values, List<MappingError> errors) {

  public RowMappingOutcome {
    values = values == null ? Map.of() : Map.copyOf(values);
    errors = errors == null ? List.of() : List.copyOf(errors);
  }

  /** 是否有字段映射失败。 */
  public boolean hasErrors() {
    return !errors.isEmpty();
  }
}
