package com.example.border.platform.app.runtime;

import com.example.border.platform.app.security.PersistentIdempotencyGate;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 订单异常场景生产装配服务。
 *
 * <p>把 YAML 权威模型、JDBC 实例、持久化幂等门、生产动作链与真实回读验证
 * 组装成单一入口，供 REST / MCP / FDE 控制面共用。
 */
public final class OrderExceptionProductionService {

  /** 默认租户。 */
  public static final String DEFAULT_TENANT = "default";

  /** 默认工作空间。 */
  public static final String DEFAULT_WORKSPACE = "ws-a";

  /** 订单对象类型。 */
  public static final String ORDER_TYPE = "oe_order";

  /** 异常工单对象类型。 */
  public static final String TICKET_TYPE = "oe_order_exception_ticket";

  /** 订单与异常工单关联关系类型。 */
  public static final String EXCEPTION_LINK_TYPE = "ORDER_HAS_EXCEPTION";

  private final ProductionOntologyStore store;
  private final PersistentIdempotencyGate idempotencyGate;
  private final OrderExceptionActionCoordinator actionCoordinator;

  /**
   * 构造生产装配服务。
   *
   * @param store 生产实例仓储
   * @param tenant 租户
   * @param workspace 工作空间
   * @param approvals 审批工作流
   * @param audit 动作审计
   */
  public OrderExceptionProductionService(
      ProductionOntologyStore store, String tenant, String workspace,
      com.example.border.platform.action.ApprovalWorkflow approvals,
      com.example.border.platform.action.InMemoryActionAudit audit) {
    this.store = store;
    this.idempotencyGate = new PersistentIdempotencyGate(store, tenant);
    this.actionCoordinator = new OrderExceptionActionCoordinator(
        store, tenant, workspace, approvals, audit);
  }

  /** 获取生产实例仓储。 */
  public ProductionOntologyStore store() {
    return store;
  }

  /** 获取持久化幂等门。 */
  public PersistentIdempotencyGate idempotencyGate() {
    return idempotencyGate;
  }

  /** 获取生产动作编排器。 */
  public OrderExceptionActionCoordinator actionCoordinator() {
    return actionCoordinator;
  }

  /**
   * 幂等导入订单与异常工单并建立关联关系。
   *
   * @param tenant 租户
   * @param orderCode 订单编号
   * @param amount 订单金额
   * @param ticketCode 异常工单编号
   * @param severity 异常等级
   * @return 订单与工单实例
   */
  public Map<String, Object> seedOrderWithTicket(
      String tenant, String orderCode, BigDecimal amount,
      String ticketCode, String severity) {
    String workspace = DEFAULT_WORKSPACE;
    com.example.border.platform.runtime.instance.ObjectInstance order =
        store.findByBusinessKey(tenant, workspace, ORDER_TYPE, orderCode).orElseGet(() -> {
          Map<String, Object> properties = new LinkedHashMap<>();
          properties.put("order_code", orderCode);
          properties.put("amount", amount == null ? BigDecimal.ZERO : amount);
          properties.put("status", "EXCEPTION");
          properties.put("exception_reason", "payment_timeout");
          properties.put("tenant_id", tenant);
          return store.saveObject(tenant, workspace, orderCode,
              new com.example.border.platform.runtime.instance.ObjectInstance(
                  "oe-order-" + orderCode, ORDER_TYPE, properties, 1));
        });
    com.example.border.platform.runtime.instance.ObjectInstance ticket =
        store.findByBusinessKey(tenant, workspace, TICKET_TYPE, ticketCode).orElseGet(() -> {
          Map<String, Object> properties = new LinkedHashMap<>();
          properties.put("ticket_code", ticketCode);
          properties.put("order_code", orderCode);
          properties.put("severity", severity);
          properties.put("resolution_status", "OPEN");
          properties.put("tenant_id", tenant);
          return store.saveObject(tenant, workspace, ticketCode,
              new com.example.border.platform.runtime.instance.ObjectInstance(
                  "oe-ticket-" + ticketCode, TICKET_TYPE, properties, 1));
        });
    store.saveRelationship(tenant, workspace,
        new com.example.border.platform.runtime.instance.RelationshipInstance(
            "oe-link-" + orderCode + "-" + ticketCode,
            EXCEPTION_LINK_TYPE,
            order.id(), ORDER_TYPE,
            ticket.id(), TICKET_TYPE));
    return Map.of("order", order, "ticket", ticket);
  }
}
