package com.example.border.platform.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** T4.4 租户用量统计测试：按租户计数，且与审计/查询记录可对账。 */
class TenantUsageMeterTest {

  @Test
  @DisplayName("用量按租户隔离并可与记录数对账")
  void usageIsTenantScopedAndReconciles() {
    TenantUsageMeter meter = new TenantUsageMeter();
    TenantId tenantA = TenantId.of("tenant-a");
    TenantId tenantB = TenantId.of("tenant-b");

    meter.recordObjectWrite(tenantA);
    meter.recordQuery(tenantA);
    meter.recordQuery(tenantA);
    meter.recordAction(tenantA);
    meter.recordAction(tenantB);

    TenantUsageMeter.Usage usageA = meter.usageOf(tenantA);
    assertThat(usageA.objectWrites()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(usageA.queries()).isEqualByComparingTo(BigDecimal.valueOf(2));
    assertThat(usageA.actions()).isEqualByComparingTo(BigDecimal.ONE);
    assertThat(meter.usageOf(tenantB).queries()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(meter.usageOf(tenantB).actions()).isEqualByComparingTo(BigDecimal.ONE);
  }

  @Test
  @DisplayName("未记录租户返回全零快照")
  void unknownTenantReturnsZero() {
    TenantUsageMeter.Usage usage = new TenantUsageMeter().usageOf(TenantId.of("missing"));

    assertThat(usage.tenantId()).isEqualTo("missing");
    assertThat(usage.objectWrites()).isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(Map.of("q", usage.queries())).containsEntry("q", BigDecimal.ZERO);
  }
}
