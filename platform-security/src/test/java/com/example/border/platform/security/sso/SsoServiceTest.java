package com.example.border.platform.security.sso;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 企业 SSO（OIDC / SAML 2.0）。
 *
 * <p>验收点：IdP 登录后进入正确 Workspace 并带正确角色；
 * 令牌过期要求重新登录；停用账号在会话期内被拒绝；本地账号模式仍可用。
 */
class SsoServiceTest {

  @Test
  @DisplayName("登录后进入正确 Workspace 并带角色")
  void loginMapsWorkspaceAndRole() {
    SsoService service = new SsoService();
    service.registerIdpAccount("user-1", "ws-a", "ANALYST");

    Session session = service.login("user-1", "oidc-token");

    assertThat(session.workspaceId()).isEqualTo("ws-a");
    assertThat(session.role()).isEqualTo("ANALYST");
  }

  @Test
  @DisplayName("令牌过期后会话失效")
  void expiredTokenRejected() {
    SsoService service = new SsoService();
    service.registerIdpAccount("user-1", "ws-a", "ANALYST");

    Session session = service.login("user-1", "expired-token");

    assertThatThrownBy(() -> service.validate(session, Instant.now().plusSeconds(7200)))
        .isInstanceOf(SsoException.class)
        .hasMessageContaining("过期");  }

  @Test
  @DisplayName("停用账号在会话期内被拒绝")
  void disabledAccountRejected() {
    SsoService service = new SsoService();
    service.registerIdpAccount("user-1", "ws-a", "ANALYST");
    Session session = service.login("user-1", "oidc-token");
    service.disable("user-1");

    assertThatThrownBy(() -> service.validate(session, Instant.now()))
        .isInstanceOf(SsoException.class)
        .hasMessageContaining("停用");
  }

  @Test
  @DisplayName("关闭 SSO 后本地账号模式仍可用")
  void localAccountWorksWithSsoDisabled() {
    SsoService service = new SsoService();
    service.disableSso();

    Session session = service.localLogin("local-user", "ws-local", "ADMIN");

    assertThat(session.workspaceId()).isEqualTo("ws-local");
    assertThat(session.provider()).isEqualTo("LOCAL");
  }

  @Test
  @DisplayName("登出后会话作废")
  void logoutInvalidatesSession() {
    SsoService service = new SsoService();
    service.registerIdpAccount("user-1", "ws-a", "ANALYST");
    Session session = service.login("user-1", "oidc-token");

    service.logout(session.token());

    assertThatThrownBy(() -> service.validate(session, Instant.now()))
        .isInstanceOf(SsoException.class)
        .hasMessageContaining("登出");
  }
}
