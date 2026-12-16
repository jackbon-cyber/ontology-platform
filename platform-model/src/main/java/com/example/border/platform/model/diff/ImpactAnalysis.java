package com.example.border.platform.model.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * 影响分析：把模型差异与依赖图交叉，得出发布前的影响清单。
 *
 * <p>同一属性上的多个依赖方各自成一项，且各自继承该变更的兼容性判定：
 * 管理员需要的是「哪一项要改」，而不是一个笼统的红灯。
 */
public final class ImpactAnalysis {

  private ImpactAnalysis() {
  }

  /**
   * 分析一次变更的影响面。
   *
   * @param diff  模型差异
   * @param graph 依赖图
   * @return 影响报告
   */
  public static ImpactReport analyze(ModelDiff diff, DependencyGraph graph) {
    List<ImpactItem> items = new ArrayList<>();
    for (Change change : diff.changes()) {
      for (Dependent dependent : graph.dependentsOf(change.propertyPath())) {
        items.add(new ImpactItem(dependent, change, change.compatibility()));
      }
    }
    return new ImpactReport(items);
  }
}
