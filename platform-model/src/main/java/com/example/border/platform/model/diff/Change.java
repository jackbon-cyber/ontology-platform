package com.example.border.platform.model.diff;

/**
 * 一处模型变更。
 *
 * @param objectType   对象类型
 * @param property     属性名；对象类型级别的变更时为 null
 * @param kind         变更种类
 * @param beforeType   变更前的类型；新增时为 null
 * @param afterType    变更后的类型；删除时为 null
 */
public record Change(
    String objectType,
    String property,
    ChangeKind kind,
    String beforeType,
    String afterType) {

  /**
   * 兼容性判定。
   *
   * <p>规则：
   * <ul>
   *   <li>新增属性 → 自动兼容（旧实例读出新属性为 null，正是规格要的行为）；
   *   <li>删除属性 → 需要人工调整（旧数据无处安放）；
   *   <li>类型变化 → 需要人工调整（可能截断或解析失败）。
   * </ul>
   *
   * <p>刻意不把「string → 更大的 string」之类算作兼容：类型系统里没有宽度信息，
   * 猜测比保守更容易出事。
   */
  public Compatibility compatibility() {
    return switch (kind) {
      case ADDED -> Compatibility.COMPATIBLE;
      case REMOVED, MODIFIED -> Compatibility.NEEDS_MANUAL_FIX;
    };
  }

  /** 可读描述，用于影响清单与审计。 */
  public String describe() {
    if (property == null) {
      return objectType + " " + kind;
    }
    return switch (kind) {
      case ADDED -> objectType + "." + property + " 新增 (" + afterType + ")";
      case REMOVED -> objectType + "." + property + " 删除 (原 " + beforeType + ")";
      case MODIFIED -> objectType + "." + property + " 类型 " + beforeType + " → " + afterType;
    };
  }

  /** 该变更对应的属性全名，如 {@code Customer.credit_level}。 */
  public String propertyPath() {
    return property == null ? objectType : objectType + "." + property;
  }
}
