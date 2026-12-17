package com.example.border.platform.app.security;

import com.example.border.platform.security.audit.AppendOnlyAuditStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 对写方法（POST/PUT/DELETE）统一施加 RBAC 判定，并记录审计。
 *
 * <p>为什么用拦截器而不是在每个方法里调用：新增端点时不可能忘记，
 * 因为判定与端点实现无关；读方法（GET/HEAD/OPTIONS）直接放行。
 *
 * <p>审计只记录被允许的写操作：被拒绝的请求没有改变任何数据，
 * 记成「已执行」会污染审计链。拒绝事件由 HTTP 日志与 403 响应承担。
 */
public class WriteAuthorizationInterceptor implements HandlerInterceptor {

  private final WriteAuthorizer authorizer;
  private final AppendOnlyAuditStore auditStore;

  public WriteAuthorizationInterceptor(WriteAuthorizer authorizer, AppendOnlyAuditStore auditStore) {
    this.authorizer = authorizer;
    this.auditStore = auditStore;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
    String method = request.getMethod();
    boolean isWrite = "POST".equals(method) || "PUT".equals(method)
        || "DELETE".equals(method) || "PATCH".equals(method);
    if (!isWrite) {
      return true;
    }
    // 浏览器跨源预检不带业务头，必须放行，否则所有写请求都会先被拦死。
    if ("OPTIONS".equals(method)) {
      return true;
    }
    String actorId = request.getHeader(WriteAuthorizer.ACTOR_ID_HEADER);
    authorizer.requireWrite(
        actorId,
        request.getHeader(WriteAuthorizer.ACTOR_ROLE_HEADER),
        resourceOf(request),
        method.toLowerCase(java.util.Locale.ROOT));
    // 授权通过才记录：动作 + 主体 + 目标（路径）。
    auditStore.append(method + " " + request.getRequestURI(), actorId == null ? "anonymous" : actorId);
    return true;
  }

  /** 从路径推导资源类型，如 {@code /api/model/events/x} → {@code events}。 */
  private static String resourceOf(HttpServletRequest request) {
    String path = request.getRequestURI();
    String prefix = "/api/model/";
    int index = path.indexOf(prefix);
    if (index < 0) {
      return "model";
    }
    String rest = path.substring(index + prefix.length());
    int slash = rest.indexOf('/');
    return slash < 0 ? rest : rest.substring(0, slash);
  }
}
