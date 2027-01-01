package com.example.border.platform.app.runtime;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.action.ApprovalWorkflow;
import com.example.border.platform.action.InMemoryActionAudit;
import com.example.border.platform.app.security.PersistentIdempotencyGate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户 VIP 域生产编排器：把 YAML 动作定义、持久化幂等门、CRM 同步桩与审计装配为单入口。
 *
 * <p>与订单异常域完全隔离，默认域仍为 order-exception（ADR-0008）。
 */
public final class CustomerVipProductionService {

    /** 客户对象类型。 */
    public static final String CUSTOMER_TYPE = "cv_customer";

    /** 客户等级变更动作。 */
    public static final String CHANGE_LEVEL_ACTION = "ChangeLevel";

    /** 目标 VIP 等级。 */
    public static final String VIP_LEVEL = "VIP";

    private final ProductionOntologyStore store;
    private final CrmSyncStub crmSyncStub;
    private final PersistentIdempotencyGate idempotencyGate;
    private final ApprovalWorkflow approvals;
    private final InMemoryActionAudit audit;

    /**
     * 构造客户 VIP 域服务。
     *
     * @param store 生产实例仓储
     * @param tenant 租户
     * @param approvals 审批工作流
     * @param audit 动作审计
     * @param crmSyncStub CRM 同步桩
     */
    public CustomerVipProductionService(
            ProductionOntologyStore store, String tenant, ApprovalWorkflow approvals,
            InMemoryActionAudit audit, CrmSyncStub crmSyncStub) {
        this.store = store;
        this.crmSyncStub = crmSyncStub;
        this.idempotencyGate = new PersistentIdempotencyGate(store, tenant);
        this.approvals = approvals;
        this.audit = audit;
    }

    /** 获取 CRM 同步桩。 */
    public CrmSyncStub crmSyncStub() {
        return crmSyncStub;
    }

    /** 获取持久化幂等门。 */
    public PersistentIdempotencyGate idempotencyGate() {
        return idempotencyGate;
    }

    /**
     * 幂等写入客户实例供资格与动作链使用。
     *
     * @param tenant 租户
     * @param customerCode 客户编号
     * @param properties 客户属性
     * @return 客户实例
     */
    public com.example.border.platform.runtime.instance.ObjectInstance seedCustomer(
            String tenant, String customerCode, Map<String, Object> properties) {
        Map<String, Object> saved = new LinkedHashMap<>(properties);
        saved.putIfAbsent("customer_code", customerCode);
        saved.putIfAbsent("level", "STANDARD");
        saved.putIfAbsent("tenant_id", tenant);
        return store.saveObject(tenant, OrderExceptionProductionService.DEFAULT_WORKSPACE,
                customerCode, new com.example.border.platform.runtime.instance.ObjectInstance(
                    "cv-customer-" + customerCode, CUSTOMER_TYPE, saved, 1));
    }

    /**
     * 按客户编号读取客户实例。
     *
     * @param tenant 租户
     * @param customerCode 客户编号
     * @return 客户实例
     */
    public java.util.Optional<com.example.border.platform.runtime.instance.ObjectInstance> findCustomer(
            String tenant, String customerCode) {
        return store.findByBusinessKey(tenant, OrderExceptionProductionService.DEFAULT_WORKSPACE,
                CUSTOMER_TYPE, customerCode);
    }

    /**
     * 执行 ChangeLevel 动作：幂等门 → 审批_required → 等级更新 → CRM 同步 → 审计。
     *
     * @param tenant 租户
     * @param request 动作请求
     * @return 执行结果，含 status、customerCode 与 crmSyncedLevel
     */
    public Map<String, Object> executeChangeLevel(String tenant, ActionRequest request) {
        String customerCode = String.valueOf(request.params().get("customer_code"));
        String targetLevel = String.valueOf(request.params().getOrDefault("target_level", VIP_LEVEL));
        if (!VIP_LEVEL.equals(targetLevel)) {
            return Map.of("status", "REJECTED", "reason", "目标等级不受支持");
        }
        if (!idempotencyGate.claim(request)) {
            return Map.of("status", "DUPLICATE", "customerCode", customerCode);
        }
        if (Boolean.TRUE.equals(request.params().get("approval_required"))) {
            String approvalId = approvals.create(CHANGE_LEVEL_ACTION);
            if (!Boolean.TRUE.equals(request.params().get("approval_granted"))) {
                return Map.of("status", "WAITING_APPROVAL", "customerCode", customerCode,
                        "approvalId", approvalId);
            }
            approvals.approve(approvalId, "customer_approver");
        }
        findCustomer(tenant, customerCode).ifPresent(instance -> {
            Map<String, Object> properties = new LinkedHashMap<>(instance.properties());
            properties.put("level", VIP_LEVEL);
            store.saveObject(tenant, OrderExceptionProductionService.DEFAULT_WORKSPACE,
                    customerCode, new com.example.border.platform.runtime.instance.ObjectInstance(
                        instance.id(), CUSTOMER_TYPE, properties, instance.version() + 1));
        });
        boolean simulateDesync = Boolean.TRUE.equals(request.params().get("simulate_crm_desync"));
        String synced = crmSyncStub.syncLevel(customerCode, simulateDesync ? "STANDARD" : VIP_LEVEL);
        idempotencyGate.markSucceeded(request.idempotencyKey());
        audit.record(CHANGE_LEVEL_ACTION, request.idempotencyKey());
        return Map.of("status", "SUCCEEDED", "customerCode", customerCode,
                "crmSyncedLevel", synced);
    }
}
