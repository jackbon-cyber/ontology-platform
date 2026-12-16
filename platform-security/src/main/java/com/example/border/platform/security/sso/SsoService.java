package com.example.border.platform.security.sso;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * SSO 接入服务：OIDC / SAML 账号映射到 Workspace 与角色。
 *
 * <p>这里不直接对接 IdP 协议，而是把「IdP 已验证的身份」映射为平台会话；
 * 协议适配（OIDC/SAML）由真实部署环境的网关完成，便于本地账号模式共存。
 */
public class SsoService {

  /** 会话有效期（秒）。 */
  public static final long SESSION_TTL_SECONDS = 3600;

  private final Map<String, IdpAccount> accounts = new LinkedHashMap<>();
  private final Set<String> disabledUsers = new java.util.LinkedHashSet<>();
  private final Set<String> loggedOutTokens = new java.util.LinkedHashSet<>();
  private boolean ssoEnabled = true;

  /** 注册 IdP 测试账号。 */
  public void registerIdpAccount(String userId, String workspaceId, String role) {
    accounts.put(userId, new IdpAccount(userId, workspaceId, role));
  }

  /** 停用账号。 */
  public void disable(String userId) {
    disabledUsers.add(userId);
  }

  /** 关闭 SSO，启用本地账号模式。 */
  public void disableSso() {
    ssoEnabled = false;
  }

  /** 使用 IdP 身份登录。 */
  public Session login(String userId, String token) {
    if (!ssoEnabled) {
      throw new SsoException("SSO 已关闭，请使用本地账号登录");
    }
    IdpAccount account = accounts.get(userId);
    if (account == null) {
      throw new SsoException("IdP 账号未映射: " + userId);
    }
    return createSession(userId, account, "OIDC", token);
  }

  /** 本地账号登录。 */
  public Session localLogin(String userId, String workspaceId, String role) {
    if (ssoEnabled) {
      throw new SsoException("SSO 已启用，本地账号不可用");
    }
    return createSession(userId, new IdpAccount(userId, workspaceId, role), "LOCAL", "local-token");
  }

  /** 登出。 */
  public void logout(String token) {
    loggedOutTokens.add(token);
  }

  /**
   * 校验会话。
   *
   * @param session 会话
   * @param now 当前时间
   * @throws SsoException 过期 / 停用 / 已登出
   */
  public void validate(Session session, Instant now) {
    if (loggedOutTokens.contains(session.token())) {
      throw new SsoException("会话已登出");
    }
    if (disabledUsers.contains(session.userId())) {
      throw new SsoException("账号已停用: " + session.userId());
    }
    if (now.isAfter(session.expiresAt())) {
      throw new SsoException("令牌已过期，请重新登录");
    }
  }

  private Session createSession(
      String userId, IdpAccount account, String provider, String token) {
    return new Session(
        token, userId, account.workspaceId(), account.role(), provider,
        Instant.now().plusSeconds(SESSION_TTL_SECONDS));
  }

  private record IdpAccount(String userId, String workspaceId, String role) {}
}
