package com.example.border.platform.model.diff;

import java.util.List;

/**
 * 影响分析报告。
 *
 * @param items 受影响的依赖方清单
 */
public record ImpactReport(List<ImpactItem> items) {

  public ImpactReport {
    items = items == null ? List.of() : List.copyOf(items);
  }

  /** 是否存在需要人工调整的项，决定能否直接发布。 */
  public boolean requiresManualReview() {
    return items.stream()
        .anyMatch(item -> item.compatibility() == Compatibility.NEEDS_MANUAL_FIX);
  }

  /** 按兼容性分组的可读摘要。 */
  public String summary() {
    long blocking = items.stream()
        .filter(item -> item.compatibility() == Compatibility.NEEDS_MANUAL_FIX)
        .count();
    return "受影响 " + items.size() + " 项，其中需要人工调整 " + blocking + " 项";
  }
}
