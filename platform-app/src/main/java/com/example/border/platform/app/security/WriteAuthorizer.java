package com.example.border.platform.app.security;

import com.example.border.platform.security.authz.AccessRequest;
import com.example.border.platform.security.authz.AuthorizationEngine;
import com.example.border.platform.security.authz.AuthorizationPolicy;
import com.example.border.platform.security.authz.Decision;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 写操作的 RBAC 判定入口。
 *
 * <p>为什么集中在一处：如果把判定散落到每个写方法里，迟早会有某个新端点忘记加。
 * 这里统一从请求头取出角色，交给已有的 {@link AuthorizationEngine} 判定，
 * 拒绝时抛出 403，并且**只返回通用文案**，不拼入资源标识之外的任何字段值。
 *
 * <p>角色约定：{@code editor} 及 {@code admin} 可写，其余（含缺省）只读。
 */
public class WriteAuthorizer {

  /** 请求头：调用者标识。 */
  public static final String ACTOR_ID_HEADER = "X-Actor-Id";

  /** 请求头：调用者角色。 */
  public static final String ACTOR_ROLE_HEADER = "X-Actor-Role";

  /** 可写角色。 */
  private static final Set<String> WRITABLE_ROLES = Set.of("editor", "admin");

  private final AuthorizationEngine engine = new AuthorizationEngine();

  /**
   * 校验写权限。
   *
   * @param actorId  调用者标识，可为 null
   * @param role     调用者角色，可为 null
   * @param resource 资源类型，如 {@code ObjectType}
   * @param action   动作，如 {@code delete}
   * @throws ResponseStatusException 403 当权限不足
   */
  public void requireWrite(String actorId, String role, String resource, String action) {
    boolean writable = role != null && WRITABLE_ROLES.contains(role.trim().toLowerCase());
    // RBAC 层：角色是否可写。ABAC/ReBAC 在本平台当前策略下与 RBAC 同源。
    AuthorizationPolicy policy = new AuthorizationPolicy(writable, writable, writable, Set.of());
    AccessRequest request = new AccessRequest(
        actorId == null ? "anonymous" : actorId, resource, action, Map.of());
    Decision decision = engine.decide(request, policy);
    if (!decision.allowed()) {
      // 只回通用文案：拒绝详情本身可能泄露资源是否存在。
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "无权执行该操作");
    }
  }
}
