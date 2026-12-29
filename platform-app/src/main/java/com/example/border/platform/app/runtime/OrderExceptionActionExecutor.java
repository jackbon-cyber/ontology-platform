package com.example.border.platform.app.runtime;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ActionResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 订单异常真实业务执行器。
 *
 * <p>为什么放在 {@code platform-app} 装配层而不是改核心 {@code ActionEngine}：
 * 核心引擎只编排前置条件、风险、审批、执行与验证，真实下游应由部署装配注入，
 * 避免把订单领域逻辑渗进通用引擎。
 */
public final class OrderExceptionActionExecutor
    implements com.example.border.platform.action.ActionExecutor {

  /** 订单对象类型。 */
  public static final String ORDER_TYPE = "oe_order";

  /** 异常工单对象类型。 */
  public static final String TICKET_TYPE = "oe_order_exception_ticket";

  /** 关联关系类型。 */
  public static final String LINK_TYPE = "ORDER_HAS_EXCEPTION";

  /** 终态常量。 */
  public static final String RESOLVED_STATUS = "RESOLVED";

  private final ProductionOntologyStore store;
  private final String tenant;
  private final String workspace;

  /**
   * 构造执行器。
   *
   * @param store 生产实例仓储
   * @param tenant 租户
   * @param workspace 工作空间
   */
  public OrderExceptionActionExecutor(
      ProductionOntologyStore store, String tenant, String workspace) {
    this.store = store;
    this.tenant = tenant;
    this.workspace = workspace;
  }

  /**
   * 执行受控动作：校验工单关系并把订单状态推进为 RESOLVED。
   *
   * @param request 动作请求
   * @param context 执行上下文
   * @return 执行结果载荷，供真实回读验证器使用
   */
  @Override
  public ActionResult execute(ActionRequest request, Map<String, Object> context) {
    String orderCode = String.valueOf(request.params().get("order_code"));
    String ticketCode = String.valueOf(request.params().get("ticket_code"));
    com.example.border.platform.runtime.instance.ObjectInstance order =
        store.findByBusinessKey(tenant, workspace, ORDER_TYPE, orderCode)
            .orElseThrow(() -> new IllegalStateException("订单不存在: " + orderCode));
    com.example.border.platform.runtime.instance.ObjectInstance ticket =
        store.findByBusinessKey(tenant, workspace, TICKET_TYPE, ticketCode)
            .orElseThrow(() -> new IllegalStateException("异常工单不存在: " + ticketCode));
    boolean linked = store.findRelationshipsFrom(tenant, workspace, order.id()).stream()
        .anyMatch(relationship -> Objects.equals(LINK_TYPE, relationship.relationshipType())
            && Objects.equals(ticket.id(), relationship.toObjectId()));
    if (!linked) {
      throw new IllegalStateException("订单与异常工单无关联关系，禁止执行处理动作");
    }
    Map<String, Object> updated = new LinkedHashMap<>(order.properties());
    updated.put("status", RESOLVED_STATUS);
    updated.put("exception_reason", request.params().getOrDefault("resolution_note", ""));
    store.saveObject(tenant, workspace, orderCode,
        new com.example.border.platform.runtime.instance.ObjectInstance(
            order.id(), ORDER_TYPE, updated, order.version() + 1));
    Map<String, Object> ticketProperties = new LinkedHashMap<>(ticket.properties());
    ticketProperties.put("resolution_status", RESOLVED_STATUS);
    ticketProperties.put("resolution_note", request.params().getOrDefault("resolution_note", ""));
    store.saveObject(tenant, workspace, ticketCode,
        new com.example.border.platform.runtime.instance.ObjectInstance(
            ticket.id(), TICKET_TYPE, ticketProperties, ticket.version() + 1));
    return new ActionResult(Map.of("order_code", orderCode, "ticket_code", ticketCode));
  }
}
