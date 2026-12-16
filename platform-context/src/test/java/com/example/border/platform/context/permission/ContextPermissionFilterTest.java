package com.example.border.platform.context.permission;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.border.platform.context.pipeline.ContextEvidence;
import com.example.border.platform.context.pipeline.ContextObject;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Context 权限过滤。
 *
 * <p>验收点：无权客户不出现在 Package 及其 evidence 中；
 * Agent 权限小于用户时按 Agent 过滤。
 */
class ContextPermissionFilterTest {

  private ContextPackage sample() {
    return new ContextPackage(
        "ws-a", List.of("PACKAGE_BUILD"), "v3", Instant.now(),
        List.of(
            new ContextObject("C001", "Customer", java.util.Map.of()),
            new ContextObject("O001", "Order", java.util.Map.of())),
        List.of("high_risk"),
        List.of(
            new ContextEvidence("Customer:C001", null, "v3"),
            new ContextEvidence("Order:O001", null, "v3")));
  }

  @Test
  @DisplayName("无权对象从 Package 与 evidence 中一并移除")
  void unauthorizedObjectAndEvidenceRemoved() {
    ContextPermissionFilter filter = new ContextPermissionFilter();

    ContextPackage result = filter.filter(sample(), Set.of("Customer"), Set.of("Customer"));

    assertThat(result.objects()).extracting(ContextObject::objectType).containsExactly("Customer");
    assertThat(result.evidence()).extracting(ContextEvidence::source)
        .containsExactly("Customer:C001");
  }

  @Test
  @DisplayName("Agent 权限小于用户时按 Agent 过滤")
  void agentPermissionNarrowsScope() {
    ContextPermissionFilter filter = new ContextPermissionFilter();

    ContextPackage result = filter.filter(sample(), Set.of("Customer", "Order"), Set.of("Order"));

    assertThat(result.objects()).extracting(ContextObject::objectType).containsExactly("Order");
    assertThat(result.evidence()).extracting(ContextEvidence::source)
        .containsExactly("Order:O001");
  }

  @Test
  @DisplayName("无任何授权时返回空包")
  void noPermissionReturnsEmpty() {
    ContextPermissionFilter filter = new ContextPermissionFilter();

    ContextPackage result = filter.filter(sample(), Set.of("Customer", "Order"), Set.of());

    assertThat(result.objects()).isEmpty();
    assertThat(result.evidence()).isEmpty();
  }
}
