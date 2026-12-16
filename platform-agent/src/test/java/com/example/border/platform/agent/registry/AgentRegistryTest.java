package com.example.border.platform.agent.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Agent Registry 与权限。
 *
 * <p>验收点：新 Agent 初始权限为空；只授权 Customer 读时访问 Order 被拒绝；
 * 未注册 Agent 在业务层前被拒绝。
 */
class AgentRegistryTest {

  @Test
  @DisplayName("新注册 Agent 初始权限为空")
  void newAgentHasNoPermissions() {
    AgentRegistry registry = new AgentRegistry();

    AgentDefinition agent = registry.register("agent-1", "ws-a");

    assertThat(agent.allowedObjectTypes()).isEmpty();
    assertThat(agent.allowedActions()).isEmpty();
  }

  @Test
  @DisplayName("只授权 Customer 读时访问 Order 被拒绝")
  void unauthorizedObjectReadRejected() {
    AgentRegistry registry = new AgentRegistry();
    registry.register("agent-1", "ws-a");
    registry.grantObjectAccess("agent-1", "Customer");

    assertThat(registry.canRead("agent-1", "Customer")).isTrue();
    assertThatThrownBy(() -> registry.requireRead("agent-1", "Order"))
        .isInstanceOf(AgentAuthorizationException.class)
        .hasMessageContaining("Order");
  }

  @Test
  @DisplayName("未注册 Agent 在业务层前被拒绝")
  void unregisteredAgentRejected() {
    AgentRegistry registry = new AgentRegistry();

    assertThatThrownBy(() -> registry.requireRead("ghost", "Customer"))
        .isInstanceOf(AgentAuthorizationException.class)
        .hasMessageContaining("未注册");
  }

  @Test
  @DisplayName("跨 Workspace 访问被拒绝")
  void crossWorkspaceRejected() {
    AgentRegistry registry = new AgentRegistry();
    registry.register("agent-1", "ws-a");
    registry.grantObjectAccess("agent-1", "Customer");

    assertThatThrownBy(() -> registry.requireRead("agent-1", "Customer", "ws-b"))
        .isInstanceOf(AgentAuthorizationException.class)
        .hasMessageContaining("Workspace");
  }

  @Test
  @DisplayName("动作授权独立生效")
  void actionAuthorization() {
    AgentRegistry registry = new AgentRegistry();
    registry.register("agent-1", "ws-a");
    registry.grantAction("agent-1", "execute_action");

    assertThat(registry.canExecute("agent-1", "execute_action")).isTrue();
    assertThat(registry.canExecute("agent-1", "delete_all")).isFalse();
  }

  @Test
  @DisplayName("同一 Agent 重复注册返回既有定义")
  void duplicateRegistrationIsIdempotent() {
    AgentRegistry registry = new AgentRegistry();

    AgentDefinition first = registry.register("agent-1", "ws-a");
    AgentDefinition second = registry.register("agent-1", "ws-a");

    assertThat(first).isSameAs(second);
  }
}
