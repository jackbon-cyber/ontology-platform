package com.example.border.platform.model.registry;

/**
 * 模型版本的生命周期状态。
 *
 * <p>状态机放在枚举自身而不是服务层：新增状态时只改这里一处，
 * 且任何调用方都能用同一套规则判断，不会各写一份 if。
 *
 * <p>合法链路（规格规定）：
 * {@code DRAFT → VALIDATING → VALIDATED → PENDING_APPROVAL → APPROVED → PUBLISHED → RUNTIME}。
 * 另外允许两条「退回」边：校验失败回到 {@code DRAFT}，审批驳回回到 {@code VALIDATED}。
 */
public enum ModelLifecycleState {

  /** 编辑中，不可被运行时读取。 */
  DRAFT,
  /** 正在执行校验。 */
  VALIDATING,
  /** 校验通过，等待提交审批。 */
  VALIDATED,
  /** 审批中。 */
  PENDING_APPROVAL,
  /** 审批通过，等待发布。 */
  APPROVED,
  /** 已发布，等待运行时加载。 */
  PUBLISHED,
  /** 已被运行时加载，正在服务流量。 */
  RUNTIME;

  /**
   * 是否允许从当前状态跳转到目标状态。
   *
   * <p>自跳转一律拒绝：重复设置同一状态通常意味着调用方逻辑有误，
   * 静默通过会把问题藏起来。
   *
   * @param target 目标状态
   * @return 合法返回 true
   */
  public boolean canTransitionTo(ModelLifecycleState target) {
    if (target == null || target == this) {
      return false;
    }
    return switch (this) {
      case DRAFT -> target == VALIDATING;
      case VALIDATING -> target == VALIDATED || target == DRAFT;
      case VALIDATED -> target == PENDING_APPROVAL || target == DRAFT;
      case PENDING_APPROVAL -> target == APPROVED || target == VALIDATED;
      case APPROVED -> target == PUBLISHED;
      case PUBLISHED -> target == RUNTIME;
      // 运行时状态是稳定态：回滚通过注册新的运行时版本来表达，而不是原地跳转。
      case RUNTIME -> false;
    };
  }

  /**
   * 同 {@link #canTransitionTo}，但非法时抛出异常。
   *
   * @param target 目标状态
   * @throws IllegalModelTransitionException 非法跳转
   */
  public void requireTransitionTo(ModelLifecycleState target) {
    if (!canTransitionTo(target)) {
      throw new IllegalModelTransitionException(
          "非法的模型状态跳转：" + this + " → " + target);
    }
  }

  /** 该状态是否可对外服务流量。只有 {@link #RUNTIME} 是。 */
  public boolean servable() {
    return this == RUNTIME;
  }
}
