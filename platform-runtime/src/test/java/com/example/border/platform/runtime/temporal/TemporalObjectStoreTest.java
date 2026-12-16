package com.example.border.platform.runtime.temporal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 时态数据：业务时间（valid）+ 记录时间（recorded）。
 *
 * <p>验收点：修改信用等级后，查昨天返回旧值、查当前返回新值；
 * 两次结果 recorded_at 不同而 valid_from 连续；历史版本不可被覆盖。
 */
class TemporalObjectStoreTest {

  @Test
  @DisplayName("按时间点回溯：昨天旧值、今天新值")
  void asOfQuery() {
    TemporalObjectStore store = new TemporalObjectStore();
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T12:00:00Z");

    store.put("c-1", "Customer", Map.of("credit_level", "GOOD"), t1, t1);
    store.put("c-1", "Customer", Map.of("credit_level", "LOW"), t2, t2);

    assertThat(store.asOf("c-1", Instant.parse("2026-12-15T11:00:00Z"))
        .properties().get("credit_level")).isEqualTo("GOOD");
    assertThat(store.asOf("c-1", Instant.parse("2026-12-15T13:00:00Z"))
        .properties().get("credit_level")).isEqualTo("LOW");
  }

  @Test
  @DisplayName("两次结果的 recorded_at 不同、valid_from 连续")
  void dualTimeline() {
    TemporalObjectStore store = new TemporalObjectStore();
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    Instant t2 = Instant.parse("2026-12-15T12:00:00Z");

    store.put("c-1", "Customer", Map.of("credit_level", "GOOD"), t1, t1);
    store.put("c-1", "Customer", Map.of("credit_level", "LOW"), t2, t2);

    TemporalObject oldVersion = store.asOf("c-1", t1.plusSeconds(1));
    TemporalObject newVersion = store.current("c-1");
    assertThat(oldVersion.recordedAt()).isEqualTo(t1);
    assertThat(newVersion.recordedAt()).isEqualTo(t2);
    assertThat(newVersion.validFrom()).isEqualTo(t2);
    assertThat(oldVersion.validTo()).isEqualTo(t2);
  }

  @Test
  @DisplayName("默认查询当前生效版本")
  void currentReturnsLatest() {
    TemporalObjectStore store = new TemporalObjectStore();
    store.put("c-1", "Customer", Map.of("v", 1), Instant.parse("2026-01-01T00:00:00Z"),
        Instant.parse("2026-01-01T00:00:00Z"));
    store.put("c-1", "Customer", Map.of("v", 2), Instant.parse("2026-02-01T00:00:00Z"),
        Instant.parse("2026-02-01T00:00:00Z"));

    assertThat(store.current("c-1").properties().get("v")).isEqualTo(2);
  }

  @Test
  @DisplayName("历史版本不可被后续写入覆盖")
  void historyIsImmutable() {
    TemporalObjectStore store = new TemporalObjectStore();
    Instant t1 = Instant.parse("2026-12-15T10:00:00Z");
    store.put("c-1", "Customer", Map.of("v", 1), t1, t1);

    assertThatThrownBy(() -> store.put(
        "c-1", "Customer", Map.of("v", 99), t1, Instant.now()))
        .isInstanceOf(TemporalConflictException.class)
        .hasMessageContaining("历史");
  }

  @Test
  @DisplayName("业务时间与记录时间倒置被拒绝")
  void invalidTimelineRejected() {
    TemporalObjectStore store = new TemporalObjectStore();
    Instant t = Instant.parse("2026-12-15T10:00:00Z");

    assertThatThrownBy(() -> store.put(
        "c-1", "Customer", Map.of(), t, t.minusSeconds(1)))
        .isInstanceOf(TemporalConflictException.class);
  }
}
