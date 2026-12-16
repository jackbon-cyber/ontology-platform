package com.example.border.platform.security.authz;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * RBAC / ABAC / ReBAC 三层权限判定。
 *
 * <p>最严格者胜：任一层拒绝即整体拒绝，并明确指出拒绝层。
 * 拒绝消息只包含对象标识、动作与拒绝层，绝不拼入业务字段值——
 * 「你无权访问 credit_level=LOW 的客户」本身就已经泄露了 LOW。
 */
public class AuthorizationEngine {

  private static final String LAYER_RBAC = "RBAC";
  private static final String LAYER_ABAC = "ABAC";
  private static final String LAYER_REBAC = "REBAC";
  private static final List<String> DEFAULT_FIELDS = List.of("name", "credit_level", "status");

  /**
   * 判定访问。
   *
   * @param request 访问请求
   * @param policy 当前策略
   * @return 判定结果
   */
  public Decision decide(AccessRequest request, AuthorizationPolicy policy) {
    String denyingLayer = null;
    if (!policy.rbacAllowed()) {
      denyingLayer = LAYER_RBAC;
    } else if (!policy.abacAllowed()) {
      denyingLayer = LAYER_ABAC;
    } else if (!policy.rebacAllowed()) {
      denyingLayer = LAYER_REBAC;
    }
    if (denyingLayer != null) {
      return new Decision(
          false, denyingLayer,
          "拒绝访问：对象 " + request.objectType() + " 的操作 " + request.action()
              + " 未通过 " + denyingLayer + " 层授权",
          Set.of(), List.of());
    }
    List<String> fields = new ArrayList<>(DEFAULT_FIELDS);
    fields.removeAll(policy.maskedAttributes());
    return new Decision(
        true, null, "允许访问", policy.maskedAttributes(), List.copyOf(fields));
  }

  /**
   * 判定并在拒绝时抛异常。
   *
   * @param request 访问请求
   * @param policy 当前策略
   * @throws AccessDeniedException 任一层拒绝
   */
  public void require(AccessRequest request, AuthorizationPolicy policy) {
    Decision decision = decide(request, policy);
    if (!decision.allowed()) {
      throw new AccessDeniedException(decision.message());
    }
  }
}
