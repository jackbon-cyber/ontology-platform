package com.example.border.platform.model.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * 两个模型快照之间的差异。
 *
 * <p>结果稳定有序（先按对象类型、再按属性名），因此同一对快照
 * 任何时候算出来的列表都一样，可直接用于审计比对与快照测试。
 *
 * @param changes 变更列表
 */
public record ModelDiff(List<Change> changes) {

  public ModelDiff {
    changes = changes == null ? List.of() : List.copyOf(changes);
  }

  /**
   * 计算差异。
   *
   * @param before 变更前
   * @param after  变更后
   * @return 差异
   */
  public static ModelDiff between(ModelSnapshot before, ModelSnapshot after) {
    List<Change> changes = new ArrayList<>();
    TreeSet<String> allTypes = new TreeSet<>(before.objectTypes());
    allTypes.addAll(after.objectTypes());

    for (String type : allTypes) {
      var beforeProperties = before.properties(type);
      var afterProperties = after.properties(type);

      if (beforeProperties.isEmpty() && !afterProperties.isEmpty()
          && !before.objectTypes().contains(type)) {
        // 新增对象类型：整体记一条，属性细节留待后续展开。
        changes.add(new Change(type, null, ChangeKind.ADDED, null, null));
        continue;
      }
      if (!beforeProperties.isEmpty() && afterProperties.isEmpty()
          && !after.objectTypes().contains(type)) {
        changes.add(new Change(type, null, ChangeKind.REMOVED, null, null));
        continue;
      }

      TreeSet<String> allProperties = new TreeSet<>(beforeProperties.keySet());
      allProperties.addAll(afterProperties.keySet());
      for (String property : allProperties) {
        String beforeType = beforeProperties.get(property);
        String afterType = afterProperties.get(property);
        if (beforeType == null) {
          changes.add(new Change(type, property, ChangeKind.ADDED, null, afterType));
        } else if (afterType == null) {
          changes.add(new Change(type, property, ChangeKind.REMOVED, beforeType, null));
        } else if (!beforeType.equals(afterType)) {
          changes.add(new Change(type, property, ChangeKind.MODIFIED, beforeType, afterType));
        }
      }
    }
    return new ModelDiff(changes);
  }

  /** 是否需要人工调整的变更。 */
  public List<Change> breakingChanges() {
    return changes.stream()
        .filter(change -> change.compatibility() == Compatibility.NEEDS_MANUAL_FIX)
        .toList();
  }

  /** 是否含破坏性变更。 */
  public boolean hasBreakingChanges() {
    return !breakingChanges().isEmpty();
  }

  /** 是否无任何变更。 */
  public boolean isEmpty() {
    return changes.isEmpty();
  }
}
