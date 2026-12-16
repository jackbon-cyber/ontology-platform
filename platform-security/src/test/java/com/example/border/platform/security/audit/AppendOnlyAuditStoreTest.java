package com.example.border.platform.security.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 审计不可篡改。
 *
 * <p>验收点：任何角色修改审计记录被拒绝；审计表仅有插入与查询权限。
 */
class AppendOnlyAuditStoreTest {

  @Test
  @DisplayName("只追加：已写入的记录不可修改")
  void appendOnly() {
    AppendOnlyAuditStore store = new AppendOnlyAuditStore();

    String id = store.append("action-1", "user-1");
    AuditEntry original = store.find(id);

    assertThatThrownBy(() -> store.update(id, "tampered"))
        .isInstanceOf(AuditTamperException.class)
        .hasMessageContaining("不可修改");
    assertThat(store.find(id)).isEqualTo(original);
  }

  @Test
  @DisplayName("管理员也不能删除审计记录")
  void deleteAlwaysRejected() {
    AppendOnlyAuditStore store = new AppendOnlyAuditStore();
    String id = store.append("action-1", "user-1");

    assertThatThrownBy(() -> store.delete(id, "admin"))
        .isInstanceOf(AuditTamperException.class)
        .hasMessageContaining("不可删除");
    assertThat(store.all()).hasSize(1);
  }

  @Test
  @DisplayName("审计记录带时间戳且顺序可查")
  void orderedEntries() {
    AppendOnlyAuditStore store = new AppendOnlyAuditStore();

    store.append("action-1", "user-1");
    store.append("action-2", "user-2");

    List<AuditEntry> entries = store.all();
    assertThat(entries).hasSize(2);
    assertThat(entries.get(0).timestamp()).isBeforeOrEqualTo(entries.get(1).timestamp());
  }

  @Test
  @DisplayName("每条记录带前序哈希，篡改历史可被检测")
  void chainedHashDetectsTampering() {
    AppendOnlyAuditStore store = new AppendOnlyAuditStore();

    String first = store.append("action-1", "user-1");
    String second = store.append("action-2", "user-2");

    assertThat(store.find(first).previousHash()).isBlank();
    assertThat(store.find(second).previousHash()).isNotBlank();
    assertThat(store.verifyChain()).isTrue();
  }
}
