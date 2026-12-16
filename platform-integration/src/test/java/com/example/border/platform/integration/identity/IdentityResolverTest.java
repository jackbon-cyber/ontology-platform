package com.example.border.platform.integration.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Identity Resolution：跨系统同一实体识别。
 *
 * <p>规格的三个验收点：
 * 1. CRM 与 ERP 的同一条客户记录被识别为同一实例，内部标识唯一；
 * 2. 相似但权威标识不同的记录不自动合并，进人工确认队列；
 * 3. 合并可回溯、可拆分。
 */
class IdentityResolverTest {

  private IdentityResolver resolver;

  @BeforeEach
  void setUp() {
    resolver = new IdentityResolver();
    resolver.registerMatchKeys("Customer", List.of("taxId", "phone"));
  }

  @Test
  @DisplayName("同一实体在不同系统的标识归到同一个内部标识下")
  void sameEntityAcrossSystems() {
    String crm = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"),
        Map.of("taxId", "91310000XYZ"));
    String erp = resolver.resolve("Customer",
        new ExternalIdentity("ERP", "customer_code", "KH-2024-001"),
        Map.of("taxId", "91310000XYZ"));

    assertThat(erp).isEqualTo(crm);
  }

  @Test
  @DisplayName("内部标识稳定：同一外部标识多次解析得到同一值")
  void internalIdIsStable() {
    ExternalIdentity identity = new ExternalIdentity("CRM", "customer_id", "C001");

    assertThat(resolver.resolve("Customer", identity))
        .isEqualTo(resolver.resolve("Customer", identity));
  }

  @Test
  @DisplayName("不同实体拿到不同内部标识")
  void differentEntitiesGetDifferentIds() {
    String first = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "A"));
    String second = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C002"), Map.of("taxId", "B"));

    assertThat(first).isNotEqualTo(second);
  }

  @Test
  @DisplayName("已记录的外部身份全部挂在同一内部标识下")
  void allExternalIdentitiesAreRecorded() {
    String internalId = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "T1"));
    resolver.resolve("Customer",
        new ExternalIdentity("ERP", "customer_code", "KH-2024-001"), Map.of("taxId", "T1"));

    List<ExternalIdentity> identities = resolver.identitiesOf(internalId);

    assertThat(identities).hasSize(2);
    assertThat(identities).extracting(ExternalIdentity::system).containsExactly("CRM", "ERP");
  }

  @Test
  @DisplayName("相似但权威标识不同：不自动合并，进人工确认队列")
  void ambiguousMatchGoesToManualQueue() {
    String existing = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "A"));

    MergeCandidate candidate = resolver.proposeMerge(
        "Customer",
        new ExternalIdentity("LEGACY", "customer_no", "C001-OLD"),
        Map.of("taxId", "B"),
        MatchEvidence.of(Map.of("name", 0.95, "phone", 0.9)),
        existing);

    assertThat(candidate.autoMerged()).isFalse();
    assertThat(resolver.pendingCandidates()).hasSize(1);
    assertThat(candidate.confidence()).isBetween(0.0, 1.0);
    assertThat(candidate.describe()).contains("name").contains("phone");
  }

  @Test
  @DisplayName("权威字段一致且证据充分时才自动合并")
  void exactMatchMergesAutomatically() {
    resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "T1"));

    MergeCandidate candidate = resolver.proposeMerge(
        "Customer",
        new ExternalIdentity("ERP", "customer_code", "KH-1"),
        Map.of("taxId", "T1"),
        MatchEvidence.of(Map.of("name", 1.0, "phone", 1.0)));

    assertThat(candidate.autoMerged()).isTrue();
    assertThat(resolver.pendingCandidates()).isEmpty();
  }

  @Test
  @DisplayName("证据不足时不进队列，避免噪声淹没人工审核")
  void lowConfidenceIsNotQueued() {
    resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "A"));

    resolver.proposeMerge(
        "Customer",
        new ExternalIdentity("LEGACY", "customer_no", "L1"),
        Map.of("taxId", "B"),
        MatchEvidence.of(Map.of("name", 0.2)));

    assertThat(resolver.pendingCandidates()).isEmpty();
  }

  @Test
  @DisplayName("人工确认候选后完成合并")
  void confirmCandidateMerges() {
    String existing = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "A"));
    MergeCandidate candidate = resolver.proposeMerge(
        "Customer",
        new ExternalIdentity("LEGACY", "customer_no", "L1"),
        Map.of("taxId", "B"),
        MatchEvidence.of(Map.of("name", 0.95)),
        existing);

    resolver.confirm(candidate);

    assertThat(resolver.pendingCandidates()).isEmpty();
    assertThat(resolver.identitiesOf(existing))
        .extracting(ExternalIdentity::system).contains("CRM", "LEGACY");
  }

  @Test
  @DisplayName("合并可拆分，且拆分后映射链保留")
  void mergeCanBeSplitWithHistory() {
    String target = resolver.resolve("Customer",
        new ExternalIdentity("CRM", "customer_id", "C001"), Map.of("taxId", "A"));
    String source = resolver.resolve("Customer",
        new ExternalIdentity("ERP", "customer_code", "KH-1"), Map.of("taxId", "B"));

    resolver.merge(target, source);
    assertThat(resolver.identitiesOf(target)).extracting(ExternalIdentity::system)
        .contains("CRM", "ERP");

    resolver.split(target, source);

    assertThat(resolver.identitiesOf(target)).extracting(ExternalIdentity::system)
        .containsExactly("CRM");
    // 映射链完整保留：能查到曾经发生过这次合并。
    assertThat(resolver.mergeHistory()).hasSize(1);
    assertThat(resolver.mergeHistory().get(0).splitAt()).isNotNull();
  }

  @Test
  @DisplayName("同一外部标识不会重复登记")
  void externalIdentityIsNotDuplicated() {
    ExternalIdentity identity = new ExternalIdentity("CRM", "customer_id", "C001");
    String internalId = resolver.resolve("Customer", identity);
    resolver.resolve("Customer", identity);

    assertThat(resolver.identitiesOf(internalId)).hasSize(1);
  }

  @Test
  @DisplayName("不同对象类型互不干扰")
  void objectTypesAreIsolated() {
    String customer = resolver.resolve("Customer", new ExternalIdentity("CRM", "id", "X1"));
    String order = resolver.resolve("Order", new ExternalIdentity("CRM", "id", "X1"));

    assertThat(customer).isNotEqualTo(order);
  }

  @Test
  @DisplayName("未登记的权威字段不影响解析")
  void withoutMatchKeysFallsBackToIdentity() {
    IdentityResolver plain = new IdentityResolver();

    String first = plain.resolve("Customer", new ExternalIdentity("CRM", "id", "X1"));
    String second = plain.resolve("Customer", new ExternalIdentity("ERP", "id", "X2"));

    assertThat(first).isNotEqualTo(second);
  }
}
