package com.example.border.platform.app.web;

import com.example.border.platform.action.ActionRequest;
import com.example.border.platform.app.runtime.CustomerVipProductionService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 客户 VIP 域受控入口：仅在 {@code ontology.active-domain=customer-vip} 时注册。
 *
 * <p>与既有订单异常端点完全隔离，避免改变默认生产路径契约（ADR-0008）。
 */
@RestController
@RequestMapping("/api/customer-vip")
public final class CustomerVipController {

    /** 默认租户。 */
    private static final String DEFAULT_TENANT = "default";

    private final CustomerVipProductionService service;

    /**
     * 构造控制器。
     *
     * @param service 客户 VIP 域服务
     */
    public CustomerVipController(CustomerVipProductionService service) {
        this.service = service;
    }

    /**
     * 判定客户 VIP 升级资格。
     *
     * @param body 客户属性
     * @return 资格判定结果
     */
    @PostMapping("/eligibility")
    public Map<String, Object> eligibility(@RequestBody Map<String, Object> body) {
        return com.example.border.platform.app.runtime.VipEligibilityFunction.assess(body);
    }

    /**
     * 执行 ChangeLevel 受控动作。
     *
     * @param body 动作参数
     * @return 动作执行结果
     */
    @PostMapping("/change-level")
    public Map<String, Object> changeLevel(@RequestBody Map<String, Object> body) {
        String actionId = String.valueOf(body.getOrDefault("action_id", "ChangeLevel"));
        if (!CustomerVipProductionService.CHANGE_LEVEL_ACTION.equals(actionId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "仅允许 ChangeLevel 动作");
        }
        ActionRequest request = new ActionRequest(
                CustomerVipProductionService.CHANGE_LEVEL_ACTION,
                String.valueOf(body.getOrDefault("idempotency_key", "")),
                body);
        return service.executeChangeLevel(tenantOf(body), request);
    }

    /**
     * 回读 CRM 同步后的客户等级。
     *
     * @param customerCode 客户编号
     * @return 同步状态
     */
    @GetMapping("/crm-state")
    public Map<String, Object> crmState(@RequestParam String customerCode) {
        String synced = service.crmSyncStub().readLevel(customerCode);
        return Map.of("customerCode", customerCode,
                "stateKey", com.example.border.platform.app.runtime.CrmSyncStub.stateKey(customerCode),
                "syncedLevel", synced == null ? "" : synced,
                "present", synced != null);
    }

    /**
     * 幂等写入客户实例。
     *
     * @param body 客户属性
     * @return 客户编号与等级
     */
    @PostMapping("/customers")
    public Map<String, Object> seedCustomer(@RequestBody Map<String, Object> body) {
        String customerCode = String.valueOf(body.get("customer_code"));
        var instance = service.seedCustomer(tenantOf(body), customerCode, body);
        return Map.of("customerCode", customerCode, "level",
                String.valueOf(instance.properties().get("level")));
    }

    private static String tenantOf(Map<String, Object> body) {
        return String.valueOf(body.getOrDefault("tenant_id", DEFAULT_TENANT));
    }
}
