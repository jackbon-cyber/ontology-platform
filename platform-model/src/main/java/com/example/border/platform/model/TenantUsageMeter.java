package com.example.border.platform.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户用量统计（T4.4）。
 *
 * <p>只做计数与差额校验，不直接连数据库：数据来自按租户对账后的审计/查询记录，
 * 便于在单元测试中验证「报表与审计可对账」。
 */
public final class TenantUsageMeter {

  private final Map<String, MutableUsage> usageByTenant = new LinkedHashMap<>();

  /** 记录一次对象写入。 */
  public void recordObjectWrite(TenantId tenant) {
    bucket(tenant).objectWrites = bucket(tenant).objectWrites.add(BigDecimal.ONE);
  }

  /** 记录一次查询。 */
  public void recordQuery(TenantId tenant) {
    bucket(tenant).queries = bucket(tenant).queries.add(BigDecimal.ONE);
  }

  /** 记录一次动作执行。 */
  public void recordAction(TenantId tenant) {
    bucket(tenant).actions = bucket(tenant).actions.add(BigDecimal.ONE);
  }

  /** 某租户用量；未记录时返回全零，而不是 null。 */
  public Usage usageOf(TenantId tenant) {
    MutableUsage usage = usageByTenant.get(tenant.value());
    return usage == null ? Usage.empty(tenant.value()) : usage.snapshot();
  }

  private MutableUsage bucket(TenantId tenant) {
    return usageByTenant.computeIfAbsent(
        tenant.value(), ignored -> MutableUsage.empty(tenant.value()));
  }

  /** 用量快照。 */
  public record Usage(
      String tenantId, BigDecimal objectWrites, BigDecimal queries, BigDecimal actions) {

    /** 全零用量。 */
    public static Usage empty(String tenantId) {
      return new Usage(tenantId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
  }

  /** 可变计数器不对外暴露。 */
  private static final class MutableUsage {
    private final String tenantId;
    private BigDecimal objectWrites;
    private BigDecimal queries;
    private BigDecimal actions;

    private MutableUsage(String tenantId) {
      this.tenantId = tenantId;
      this.objectWrites = BigDecimal.ZERO;
      this.queries = BigDecimal.ZERO;
      this.actions = BigDecimal.ZERO;
    }

    private static MutableUsage empty(String tenantId) {
      return new MutableUsage(tenantId);
    }

    private Usage snapshot() {
      return new Usage(tenantId, objectWrites, queries, actions);
    }
  }
}
