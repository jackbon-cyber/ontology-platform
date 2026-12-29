package com.example.border.platform.app.runtime;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ResultVerifier;
import java.util.Map;
import java.util.Objects;

/**
 * 基于真实业务状态回读的动作结果验证器。
 *
 * <p>为什么不复用默认 {@code new ResultVerifier()}：默认实现是 {@code result -> true}，
 * 只检查响应非空；本验证器读取持久化实例并比对预期状态，构成真实回读验证。
 */
public final class OrderExceptionResultVerifier extends ResultVerifier {

  /** 成功状态常量。 */
  public static final String EXPECTED_ORDER_STATUS = "RESOLVED";

  /**
   * 构造验证器，将真实回读逻辑注入基类谓词。
   *
   * @param store 生产实例仓储
   * @param tenant 租户
   * @param workspace 工作空间
   */
  public OrderExceptionResultVerifier(
      ProductionOntologyStore store, String tenant, String workspace) {
    super(result -> result instanceof Map<?, ?> payload && verifyReadback(store, tenant, workspace,
        payload));
  }

  /** 为指定动作请求生成验证所需的结果载荷。 */
  public static Map<String, Object> expectedPayload(ActionRequest request) {
    return Map.of("order_code", String.valueOf(request.params().get("order_code")));
  }

  /** 读取目标订单并比对状态。 */
  private static boolean verifyReadback(
      ProductionOntologyStore store, String tenant, String workspace, Map<?, ?> payload) {
    Object orderCode = payload.get("order_code");
    if (orderCode == null) {
      return false;
    }
    return store.findByBusinessKey(tenant, workspace, "oe_order", String.valueOf(orderCode))
        .map(instance -> instance.properties().get("status"))
        .filter(status -> Objects.equals(EXPECTED_ORDER_STATUS, String.valueOf(status)))
        .isPresent();
  }
}
