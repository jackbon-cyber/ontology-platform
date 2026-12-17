package com.example.border.platform.app.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 对写方法（POST/PUT/DELETE）统一施加 RBAC 判定。
 *
 * <p>为什么用拦截器而不是在每个方法里调用：新增端点时不可能忘记，
 * 因为判定与端点实现无关；读方法（GET/HEAD/OPTIONS）直接放行。
 */
public class WriteAuthorizationInterceptor implements HandlerInterceptor {

  private final WriteAuthorizer authorizer;

  public WriteAuthorizationInterceptor(WriteAuthorizer authorizer) {
    this.authorizer = authorizer;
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
    authorizer.requireWrite(
        request.getHeader(WriteAuthorizer.ACTOR_ID_HEADER),
        request.getHeader(WriteAuthorizer.ACTOR_ROLE_HEADER),
        resourceOf(request),
        method.toLowerCase(java.util.Locale.ROOT));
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
