package com.example.border.platform.app.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

/**
 * 生产路径签名令牌与策略评估器。
 *
 * <p>为什么不继续信任 {@code X-Actor-Role}：明文角色头任何人都能伪造，
 * 因此生产路径要求 HMAC 签名令牌；令牌缺失或签名不匹配时按最小权限拒绝。
 */
public final class ProductionAuthorizationPolicy {

  /** 签名算法常量。 */
  private static final String HMAC_ALGORITHM = "HmacSHA256";

  /** 角色声明字段名。 */
  private static final String ROLE_CLAIM = "role";

  /** 主体声明字段名。 */
  private static final String ACTOR_CLAIM = "actor";

  /** 租户声明字段名。 */
  private static final String TENANT_CLAIM = "tenant";

  /** 令牌分隔符。 */
  private static final String TOKEN_SEPARATOR = ".";

  /** 写权限角色集合。 */
  private static final Set<String> WRITABLE_ROLES =
      Set.of("editor", "admin", "order_operator", "order_approver");

  /** 审批权限角色集合。 */
  private static final Set<String> APPROVER_ROLES = Set.of("admin", "order_approver");

  private final byte[] signingKey;

  /**
   * 构造策略评估器。
   *
   * @param signingKey HMAC 签名密钥，空值时拒绝构造
   */
  public ProductionAuthorizationPolicy(String signingKey) {
    if (signingKey == null || signingKey.isBlank()) {
      throw new IllegalArgumentException("生产鉴权密钥缺失，拒绝启动");
    }
    this.signingKey = signingKey.getBytes(StandardCharsets.UTF_8);
  }

  /**
   * 签发令牌。
   *
   * @param actor 主体标识
   * @param role 角色
   * @param tenant 租户
   * @return 签名令牌
   */
  public String issue(String actor, String role, String tenant) {
    String payload = actor + TOKEN_SEPARATOR + role + TOKEN_SEPARATOR + tenant;
    return payload + TOKEN_SEPARATOR + sign(payload);
  }

  /**
   * 验证令牌并返回声明。
   *
   * @param token 签名令牌
   * @return 声明 Map；签名无效时抛安全异常
   */
  public Map<String, String> verify(String token) {
    if (token == null || token.isBlank()) {
      throw new SecurityException("缺少有效身份令牌");
    }
    String[] parts = token.split("\\.", -1);
    String expected = sign(parts[0] + TOKEN_SEPARATOR + parts[1] + TOKEN_SEPARATOR + parts[2]);
    if (parts.length != 4 || !MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), parts[3].getBytes(StandardCharsets.UTF_8))) {
      throw new SecurityException("身份令牌签名无效");
    }
    return Map.of(ACTOR_CLAIM, parts[0], ROLE_CLAIM, parts[1], TENANT_CLAIM, parts[2]);
  }

  /**
   * 判定指定角色的写权限。
   *
   * @param claims 已验证声明
   * @param resource 资源类型
   * @param action 动作
   * @return 允许时返回 true
   */
  public boolean allowsWrite(Map<String, String> claims, String resource, String action) {
    String role = claims.get(ROLE_CLAIM);
    if (role == null || !WRITABLE_ROLES.contains(role)) {
      return false;
    }
    if (resource.startsWith("approvals") && !APPROVER_ROLES.contains(role)) {
      return false;
    }
    return true;
  }

  /** 取主体标识。 */
  public static String actorOf(Map<String, String> claims) {
    return claims.getOrDefault(ACTOR_CLAIM, "anonymous");
  }

  /** 取租户标识。 */
  public static String tenantOf(Map<String, String> claims) {
    return claims.getOrDefault(TENANT_CLAIM, "default");
  }

  private String sign(String payload) {
    try {
      javax.crypto.Mac mac = javax.crypto.Mac.getInstance(HMAC_ALGORITHM);
      mac.init(new javax.crypto.spec.SecretKeySpec(signingKey, HMAC_ALGORITHM));
      return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException | java.security.InvalidKeyException exception) {
      throw new IllegalStateException("签名算法不可用", exception);
    }
  }
}
