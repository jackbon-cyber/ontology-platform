package com.example.border.platform.model.diff;

/**
 * 影响清单中的一项。
 *
 * @param dependent    被影响的依赖方
 * @param change       引起影响的变更
 * @param compatibility 兼容性判定
 */
public record ImpactItem(Dependent dependent, Change change, Compatibility compatibility) {

  /** 一句话说明，便于直接展示给管理员。 */
  public String describe() {
    return dependent.kind() + " " + dependent.name()
        + " 受 " + change.describe() + " 影响："
        + (compatibility == Compatibility.COMPATIBLE ? "自动兼容" : "需要人工调整");
  }
}
