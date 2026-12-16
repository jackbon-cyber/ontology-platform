package com.example.border.platform.security.authz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 三层权限模型：RBAC / ABAC / ReBAC。
 *
 * <p>验收点：三层冲突时以拒绝为准并说明被哪层拒绝；
 * 属性级权限为遮蔽而非整体不可见；会话中撤销权限立即生效。
 */
class AuthorizationEngineTest {

  @Test
  @DisplayName("三层全部允许时通过")
  void allLayersAllow() {
    AuthorizationEngine engine = new AuthorizationEngine();
    AccessRequest request = request("user-1", "Customer", "read", Map.of("owner", "dept-a"));

    Decision decision = engine.decide(request, policy(true, true, true));

    assertThat(decision.allowed()).isTrue();
    assertThat(decision.denyingLayer()).isNull();
  }

  @Test
  @DisplayName("任一层拒绝时整体拒绝并说明是哪层")
  void strictestLayerWins() {
    AuthorizationEngine engine = new AuthorizationEngine();
    AccessRequest request = request("user-1", "Customer", "read", Map.of());

    Decision abacDeny = engine.decide(request, policy(true, false, true));
    Decision rebacDeny = engine.decide(request, policy(true, true, false));

    assertThat(abacDeny.allowed()).isFalse();
    assertThat(abacDeny.denyingLayer()).isEqualTo("ABAC");
    assertThat(rebacDeny.denyingLayer()).isEqualTo("REBAC");
  }

  @Test
  @DisplayName("属性级权限遮蔽字段而非隐藏整个对象")
  void attributeLevelMasking() {
    AuthorizationEngine engine = new AuthorizationEngine();
    AccessRequest request = request("user-1", "Customer", "read", Map.of());

    Decision decision = engine.decide(request, policy(true, true, true, Set.of("credit_level")));

    assertThat(decision.allowed()).isTrue();
    assertThat(decision.maskedAttributes()).containsExactly("credit_level");
    assertThat(decision.fields()).doesNotContain("credit_level");
    assertThat(decision.fields()).contains("name");
  }

  @Test
  @DisplayName("会话中撤销权限立即生效")
  void revocationTakesEffectImmediately() {
    AuthorizationEngine engine = new AuthorizationEngine();
    AuthorizationPolicy policy = policy(true, true, true);
    AccessRequest request = request("user-1", "Customer", "read", Map.of());

    assertThat(engine.decide(request, policy).allowed()).isTrue();
    policy.revoke();
    assertThat(engine.decide(request, policy).allowed()).isFalse();
  }

  @Test
  @DisplayName("拒绝响应只含对象标识与所需权限，不泄露字段值")
  void denialDoesNotLeakFieldValues() {
    AuthorizationEngine engine = new AuthorizationEngine();
    AccessRequest request = request("user-1", "Customer", "read",
        Map.of("credit_level", "LOW", "phone", "13800000000"));

    Decision decision = engine.decide(request, policy(true, false, true));

    assertThat(decision.message()).contains("Customer").contains("read").contains("ABAC");
    assertThat(decision.message()).doesNotContain("LOW").doesNotContain("13800000000");
  }

  @Test
  @DisplayName("require 在拒绝时抛出可解释异常")
  void requireThrowsExplanatoryException() {
    AuthorizationEngine engine = new AuthorizationEngine();

    assertThatThrownBy(() -> engine.require(
        request("user-1", "Customer", "delete", Map.of()), policy(false, true, true)))
        .isInstanceOf(AccessDeniedException.class)
        .hasMessageContaining("RBAC");
  }

  private AccessRequest request(
      String userId, String objectType, String action, Map<String, Object> attributes) {
    return new AccessRequest(userId, objectType, action, attributes);
  }

  private AuthorizationPolicy policy(boolean rbac, boolean abac, boolean rebac) {
    return new AuthorizationPolicy(rbac, abac, rebac, Set.of());
  }

  private AuthorizationPolicy policy(
      boolean rbac, boolean abac, boolean rebac, Set<String> masked) {
    return new AuthorizationPolicy(rbac, abac, rebac, masked);
  }
}
