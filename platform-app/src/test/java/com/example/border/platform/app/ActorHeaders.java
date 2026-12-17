package com.example.border.platform.app;

import java.io.IOException;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * 测试用的调用者身份注入。
 *
 * <p>为什么需要：写操作现在统一经过 RBAC 拦截器，无身份的写请求会被 403 拒绝。
 * 既有集成测试关注的是业务行为而不是权限（权限本身由 {@code WriteAuthorizationIT} 覆盖），
 * 因此这里统一注入一个可写角色，避免每个用例都手工拼请求头。
 */
final class ActorHeaders {

  /** 默认可写角色。 */
  static final String EDITOR = "editor";

  private ActorHeaders() {
  }

  /**
   * 为模板注入可写身份；重复调用只注册一次。
   *
   * <p>幂等很重要：{@code @BeforeEach} 每个用例都会调用，
   * 若每次都追加拦截器，请求头会被设置多遍且列表无限增长。
   *
   * @param restTemplate 待注入的模板
   * @return 同一模板，便于链式使用
   */
  static TestRestTemplate withEditor(TestRestTemplate restTemplate) {
    boolean alreadyPresent = restTemplate.getRestTemplate().getInterceptors().stream()
        .anyMatch(EditorIdentityInterceptor.class::isInstance);
    if (!alreadyPresent) {
      restTemplate.getRestTemplate().getInterceptors().add(new EditorIdentityInterceptor());
    }
    return restTemplate;
  }

  /** 给每个请求加上可写身份的拦截器。 */
  private static final class EditorIdentityInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(
        HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
      request.getHeaders().set("X-Actor-Id", "test-editor");
      request.getHeaders().set("X-Actor-Role", EDITOR);
      return execution.execute(request, body);
    }
  }
}
