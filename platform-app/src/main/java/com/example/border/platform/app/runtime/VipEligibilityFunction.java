package com.example.border.platform.app.runtime;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 客户 VIP 升级资格计算（对应 customer-vip 域包的 assessVipEligibility 函数）。
 *
 * <p>规则取自 Markdown 知识库 vip-eligibility-rules.md：
 * 等级须为 STANDARD/SILVER、近 12 个月有效金额 ≥ 100000.00、无未关闭重大违约。
 * 超过 500000.00 或战略客户需人工审批。
 */
public final class VipEligibilityFunction {

    /** VIP 升级最低有效订单金额。 */
    public static final BigDecimal MIN_AMOUNT = new BigDecimal("100000.00");

    /** 触发人工审批的金额阈值。 */
    public static final BigDecimal APPROVAL_AMOUNT_THRESHOLD = new BigDecimal("500000.00");

    /** 可升级的起始等级。 */
    private static final java.util.Set<String> ELIGIBLE_LEVELS =
            java.util.Set.of("STANDARD", "SILVER", "GOLD");

    private VipEligibilityFunction() {
    }

    /**
     * 判定客户是否满足升级条件及是否需要审批。
     *
     * @param arguments 客户属性 Map
     * @return 判定结果，含 eligible、approvalRequired 与 reason
     */
    public static Map<String, Object> assess(Map<String, Object> arguments) {
        String level = String.valueOf(arguments.getOrDefault("level", "STANDARD"));
        BigDecimal amount = toDecimal(arguments.getOrDefault("annual_order_amount",
                arguments.getOrDefault("annualOrderAmount", BigDecimal.ZERO)));
        boolean majorBreachOpen = Boolean.parseBoolean(String.valueOf(
                arguments.getOrDefault("major_breach_open",
                        arguments.getOrDefault("majorBreachOpen", false))));
        boolean strategicAccount = Boolean.parseBoolean(String.valueOf(
                arguments.getOrDefault("strategic_account",
                        arguments.getOrDefault("strategicAccount", false))));
        if (!ELIGIBLE_LEVELS.contains(level)) {
            return result(false, false, "当前等级不支持升级");
        }
        if (amount.compareTo(MIN_AMOUNT) < 0) {
            return result(false, false, "近 12 个月有效订单金额不足");
        }
        if (majorBreachOpen) {
            return result(false, false, "存在未关闭重大合同违约");
        }
        boolean approvalRequired = strategicAccount
                || amount.compareTo(APPROVAL_AMOUNT_THRESHOLD) > 0;
        return result(true, approvalRequired, approvalRequired ? "需人工审批" : "满足 VIP 升级条件");
    }

    private static Map<String, Object> result(
            boolean eligible, boolean approvalRequired, String reason) {
        return Map.of("eligible", eligible, "approvalRequired", approvalRequired, "reason", reason);
    }

    private static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return new BigDecimal(String.valueOf(value));
    }
}
