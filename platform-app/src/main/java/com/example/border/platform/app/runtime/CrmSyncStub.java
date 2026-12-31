package com.example.border.platform.app.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * CRM 同步桩：为 P0 提供确定性外部系统回读面。
 *
 * <p>为什么使用内存并发 Map：P0 验收关注「工具调用成功 ≠ 业务成功」的回读闭环，
 * 外部 CRM 不可用时用同进程确定性桩保证测试可重复；生产接入真实连接器时替换此实现即可。
 */
public final class CrmSyncStub {

    /** 等级同步字段名。 */
    public static final String SYNCED_LEVEL_FIELD = "crm_synced_level";

    private final Map<String, String> customerLevels = new ConcurrentHashMap<>(16);

    /**
     * 同步客户等级。
     *
     * @param customerCode 客户编号
     * @param level 目标等级
     * @return 同步后等级
     */
    public String syncLevel(String customerCode, String level) {
        customerLevels.put(customerCode, level);
        return level;
    }

    /**
     * 回读客户等级。
     *
     * @param customerCode 客户编号
     * @return 已同步等级，未同步时返回空
     */
    public String readLevel(String customerCode) {
        return customerLevels.get(customerCode);
    }

    /**
     * 按客户编号构造回读状态键。
     *
     * @param customerCode 客户编号
     * @return 状态键
     */
    public static String stateKey(String customerCode) {
        return "customer:" + customerCode + ":" + SYNCED_LEVEL_FIELD;
    }
}
