package com.example.border.platform.app;

import com.example.border.platform.action.ActionOutcome;
import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.app.runtime.OrderExceptionProductionService;
import com.example.border.platform.app.security.ProductionAuthorizationInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 订单异常场景生产端点。
 *
 * <p>供 FDE 控制面经 HTTP 调用，覆盖种子导入与语义查询；
 * 动作通过 {@code /api/actions/execute} 的生产编排器执行。
 */
@RestController
@RequestMapping("/api/order-exception")
public final class OrderExceptionController {

  private final OrderExceptionProductionService service;

  /**
   * 构造控制器。
   *
   * @param service 生产装配服务（可选；开发模式不启用）
   */
  public OrderExceptionController(
      @org.springframework.beans.factory.annotation.Autowired(required = false)
      OrderExceptionProductionService service) {
    this.service = service;
  }

  /**
   * 幂等导入订单与异常工单。
   *
   * @param request 订单与工单参数
   * @param httpRequest 已鉴权请求
   * @return 订单与工单实例
   */
  @PostMapping("/seed")
  public Map<String, Object> seed(@RequestBody Map<String, Object> request,
      HttpServletRequest httpRequest) {
    requireProduction();
    return service.seedOrderWithTicket(
        tenantOf(httpRequest),
        String.valueOf(request.get("order_code")),
        decimalOf(request.get("amount")),
        String.valueOf(request.get("ticket_code")),
        String.valueOf(request.getOrDefault("severity", "MEDIUM")));
  }

  /**
   * 按业务属性查询订单异常对象。
   *
   * @param request 查询条件
   * @param httpRequest 已鉴权请求
   * @return 匹配实例列表
   */
  @PostMapping("/query")
  public List<Map<String, Object>> query(@RequestBody Map<String, Object> request,
      HttpServletRequest httpRequest) {
    requireProduction();
    String objectType = String.valueOf(request.getOrDefault("object_type",
        OrderExceptionProductionService.ORDER_TYPE));
    @SuppressWarnings("unchecked")
    Map<String, Object> conditions = request.get("conditions") instanceof Map<?, ?> map
        ? (Map<String, Object>) map
        : Map.of();
    return service.store().queryByProperties(tenantOf(httpRequest),
        OrderExceptionProductionService.DEFAULT_WORKSPACE, objectType, conditions).stream()
        .map(instance -> instance.properties())
        .toList();
  }

  /** 生产路径未启用时明确失败。 */
  private void requireProduction() {
    if (service == null) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "生产路径未启用");
    }
  }

  /**
   * 受控动作执行：委托生产动作编排器完成幂等与回读验证。
   *
   * @param request 动作参数
   * @return 动作结果
   */
  @PostMapping("/actions/execute")
  public ActionOutcome executeAction(@RequestBody Map<String, Object> request) {
    requireProduction();
    return service.actionCoordinator().execute(
        new ActionRequest("resolveOrderException",
            String.valueOf(request.get("idempotency_key")), request));
  }

  /** 从已验证声明中取租户。 */
  private static String tenantOf(HttpServletRequest request) {
    Object claims = request.getAttribute(ProductionAuthorizationInterceptor.CLAIMS_ATTRIBUTE);
    if (claims instanceof Map<?, ?> map) {
      return String.valueOf(map.get("tenant"));
    }
    throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "缺少已验证身份");
  }

  /** 将金额转换为 BigDecimal。 */
  private static java.math.BigDecimal decimalOf(Object value) {
    return value == null ? java.math.BigDecimal.ZERO : new java.math.BigDecimal(String.valueOf(value));
  }
}
