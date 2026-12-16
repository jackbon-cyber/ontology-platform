package com.example.border.platform.integration.identity;

import java.time.Instant;

/**
 * 一次合并的历史记录。
 *
 * <p>合并与拆分都必须留痕：规格要求「合并前后的映射链完整保留」，
 * 因此拆分的时刻写在同一条记录上，而不是把记录删掉。
 *
 * @param objectType  对象类型
 * @param targetId    保留的内部标识
 * @param sourceId    被并入的内部标识
 * @param mergedAt    合并时间
 * @param splitAt     拆分时间；未拆分为 null
 */
public record MergeRecord(
    String objectType,
    String targetId,
    String sourceId,
    Instant mergedAt,
    Instant splitAt) {

  /** 是否已拆分。 */
  public boolean split() {
    return splitAt != null;
  }

  /** 记录一次拆分（不可变，返回新记录）。 */
  public MergeRecord splitNow() {
    return new MergeRecord(objectType, targetId, sourceId, mergedAt, Instant.now());
  }
}
