package com.example.border.platform.app;

/**
 * 已废弃的重复动作端点占位类。
 *
 * <p>为什么不再注册为控制器：{@code /api/actions/execute} 已由
 * {@link AgentApiController#executeAction(Map, jakarta.servlet.http.HttpServletRequest)}
 * 统一受理并路由到 {@link OrderExceptionController#executeAction(Map)}，
 * 保留独立控制器会造成 Spring MVC 映射歧义。
 */
@Deprecated
public final class OrderExceptionActionController {

  private OrderExceptionActionController() {
  }
}
