package com.example.border.platform.app.security;

import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 生产路径全端点统一鉴权拦截器。
 *
 * <p>为什么替换原 {@code WriteAuthorizationInterceptor}：原实现只挂在
 * {@code /api/model/**}，且直接信任 {@code X-Actor-Role} 明文头，
 * 导致上下文、动作与 MCP 端点完全绕过权限判定。本拦截器覆盖全部公开路径。
 */
public final class ProductionAuthorizationInterceptor implements HandlerInterceptor {

  /** 令牌请求头。 */
  public static final String TOKEN_HEADER = "X-Auth-Token";

  /** 已验证声明的请求属性名。 */
  public static final String CLAIMS_ATTRIBUTE = "production.auth.claims";

  /** 脱敏替换文本。 */
  private static final String REDACTED = "[REDACTED]";

  /** 敏感字段关键字。 */
  private static final String SENSITIVE_HINT = "token";

  private final ProductionAuthorizationPolicy policy;
  private final AppendOnlyAuditStore auditStore;

  /**
   * 构造拦截器。
   *
   * @param policy 签名令牌与策略评估器
   * @param auditStore 审计存储
   */
  public ProductionAuthorizationInterceptor(
      ProductionAuthorizationPolicy policy, AppendOnlyAuditStore auditStore) {
    this.policy = policy;
    this.auditStore = auditStore;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    String method = request.getMethod();
    if ("OPTIONS".equals(method)) {
      return true;
    }
    try {
      Map<String, String> claims = policy.verify(request.getHeader(TOKEN_HEADER));
      request.setAttribute(CLAIMS_ATTRIBUTE, claims);
      boolean isWrite = !"GET".equals(method) && !"HEAD".equals(method);
      if (isWrite && !policy.allowsWrite(claims, resourceOf(request), method)) {
        auditStore.append("DENIED " + method + " " + sanitize(request.getRequestURI()),
            ProductionAuthorizationPolicy.actorOf(claims));
        response.setStatus(HttpStatus.FORBIDDEN.value());
        return false;
      }
      auditStore.append(method + " " + sanitize(request.getRequestURI()),
          ProductionAuthorizationPolicy.actorOf(claims));
      return true;
    } catch (SecurityException exception) {
      auditStore.append("UNAUTHORIZED " + method + " " + sanitize(request.getRequestURI()),
          "anonymous");
      response.setStatus(HttpStatus.UNAUTHORIZED.value());
      return false;
    }
  }

  /** 从请求路径推导资源类别。 */
  private static String resourceOf(HttpServletRequest request) {
    String path = request.getRequestURI();
    if (path.startsWith("/api/actions/")) {
      return "actions";
    }
    if (path.startsWith("/api/mcp/")) {
      return "mcp";
    }
    if (path.startsWith("/api/context/")) {
      return "context";
    }
    if (path.startsWith("/api/model/")) {
      return "model";
    }
    return "other";
  }

  /** 脱敏 URI 中的敏感参数。 */
  private static String sanitize(String uri) {
    String lower = uri.toLowerCase(java.util.Locale.ROOT);
    return lower.contains(SENSITIVE_HINT) ? REDACTED : uri;
  }
}
