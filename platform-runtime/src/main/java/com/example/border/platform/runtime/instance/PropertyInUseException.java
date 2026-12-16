package com.example.border.platform.runtime.instance;

/**
 * 被实例数据引用的属性不能删除。
 *
 * <p>错误信息必须含受影响实例数：规格要求「给出受影响实例数量与迁移建议」，
 * 只说「被引用」会让管理员无法判断代价。
 */
public class PropertyInUseException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int affectedInstances;

  public PropertyInUseException(String objectType, String property, int affectedInstances) {
    super("属性 " + objectType + "." + property + " 仍被 " + affectedInstances
        + " 个实例引用，无法删除。建议先迁移这些实例的数据，或将其标记为废弃。");
    this.affectedInstances = affectedInstances;
  }

  /** 受影响的实例数。 */
  public int affectedInstances() {
    return affectedInstances;
  }
}
