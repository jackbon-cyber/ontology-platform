package com.example.border.platform.integration.profiling;

/** 数据质量问题种类。 */
public enum QualityIssueKind {
  /** 主键为空。 */
  NULL_PRIMARY_KEY,
  /** 主键重复。 */
  DUPLICATE_PRIMARY_KEY,
  /** 字段类型与声明不符。 */
  TYPE_MISMATCH,
  /** 枚举取值非法。 */
  ILLEGAL_ENUM_VALUE,
  /** 空值率过高。 */
  HIGH_NULL_RATE,
  /** 映射失败。 */
  MAPPING_FAILURE,
  /** 同步异常。 */
  SYNC_ERROR
}
