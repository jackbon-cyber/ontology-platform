package com.example.border.platform.app;

import com.example.border.platform.app.security.WriteAuthorizationInterceptor;
import com.example.border.platform.app.security.WriteAuthorizer;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 跨源配置：允许 Studio 前端（不同端口）直接调用 REST 端点。
 *
 * <p>为什么需要：开发时前端跑在 Vite（15173），后端跑在 18080，
 * 端口不同即跨源；浏览器在缺少 CORS 响应头时会直接阻断响应，
 * 表现为前端拿到 {@code Failed to fetch} 而不是任何 HTTP 状态码。
 *
 * <p>为什么只放行本机来源：V1.0 是本地/内网部署，通配符 {@code *}
 * 会让任意站点都能读取本平台的模型数据。生产环境由部署配置注入允许的来源。
 */
@Configuration
public class WebCorsConfiguration implements WebMvcConfigurer {

  /** 允许的前端来源：Vite 开发服务器与常见本地端口。 */
  private static final String[] ALLOWED_ORIGIN_PATTERNS = {
      "http://localhost:*",
      "http://127.0.0.1:*"
  };

  @Override
  public void addCorsMappings(CorsRegistry registry) {
    registry.addMapping("/api/**")
        .allowedOriginPatterns(ALLOWED_ORIGIN_PATTERNS)
        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
        .allowedHeaders("*");
  }

  /**
   * 注册写操作授权拦截器。
   *
   * <p>只作用于模型 API：健康检查等运维端点不应被业务权限影响。
   */
  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new WriteAuthorizationInterceptor(new WriteAuthorizer()))
        .addPathPatterns("/api/model/**");
  }
}
