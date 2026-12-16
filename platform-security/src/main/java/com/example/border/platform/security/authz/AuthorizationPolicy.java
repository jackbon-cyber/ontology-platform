package com.example.border.platform.security.authz;

import java.util.Set;

/**
 * 三层权限策略。
 *
 * <p>每次判定读取当前策略对象，撤销后下一次判定立即生效（不做缓存）。
 *
 * @param rbacAllowed 角色权限
 * @param abacAllowed 属性权限
 * @param rebacAllowed 关系权限
 * @param maskedAttributes 需要遮蔽的字段
 */
public class AuthorizationPolicy {

  private boolean rbacAllowed;
  private boolean abacAllowed;
  private boolean rebacAllowed;
  private final Set<String> maskedAttributes;

  public AuthorizationPolicy(
      boolean rbacAllowed, boolean abacAllowed, boolean rebacAllowed,
      Set<String> maskedAttributes) {
    this.rbacAllowed = rbacAllowed;
    this.abacAllowed = abacAllowed;
    this.rebacAllowed = rebacAllowed;
    this.maskedAttributes = maskedAttributes == null ? Set.of() : Set.copyOf(maskedAttributes);
  }

  public boolean rbacAllowed() {
    return rbacAllowed;
  }

  public boolean abacAllowed() {
    return abacAllowed;
  }

  public boolean rebacAllowed() {
    return rebacAllowed;
  }

  public Set<String> maskedAttributes() {
    return maskedAttributes;
  }

  /** 撤销全部权限（模拟会话中权限回收）。 */
  public void revoke() {
    rbacAllowed = false;
    abacAllowed = false;
    rebacAllowed = false;
  }
}
