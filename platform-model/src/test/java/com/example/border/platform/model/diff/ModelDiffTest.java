package com.example.border.platform.model.diff;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 模型差异与影响分析。
 *
 * <p>规格的验收点：修改 {@code Customer.credit_level} 的类型后，
 * 影响分析要列出所有引用方，并标注每一项是「自动兼容」还是「需要人工调整」。
 */
class ModelDiffTest {

  @Test
  @DisplayName("识别新增、删除与修改的属性")
  void computesDiff() {
    ModelSnapshot before = ModelSnapshot.of(Map.of(
        "Customer", Map.of(
            "name", "string",
            "credit_level", "integer",
            "legacy_code", "string")));
    ModelSnapshot after = ModelSnapshot.of(Map.of(
        "Customer", Map.of(
            "name", "string",
            "credit_level", "string",
            "creditScore", "integer")));

    ModelDiff diff = ModelDiff.between(before, after);

    assertThat(diff.changes())
        .extracting(Change::kind)
        .contains(ChangeKind.MODIFIED, ChangeKind.REMOVED, ChangeKind.ADDED);
    assertThat(diff.changes())
        .extracting(Change::describe)
        .anySatisfy(text -> assertThat(text).contains("credit_level"));
  }

  @Test
  @DisplayName("新增可选属性判定为自动兼容")
  void addedPropertyIsCompatible() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("name", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of("name", "string", "creditScore", "integer"))));

    assertThat(diff.changes()).hasSize(1);
    assertThat(diff.changes().get(0).compatibility()).isEqualTo(Compatibility.COMPATIBLE);
  }

  @Test
  @DisplayName("类型收窄（string → integer）判定为需要人工调整")
  void narrowingTypeChangeIsBreaking() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("credit_level", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of("credit_level", "integer"))));

    assertThat(diff.changes().get(0).compatibility()).isEqualTo(Compatibility.NEEDS_MANUAL_FIX);
  }

  @Test
  @DisplayName("删除属性判定为需要人工调整")
  void removedPropertyIsBreaking() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("legacy_code", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of())));

    assertThat(diff.changes().get(0).compatibility()).isEqualTo(Compatibility.NEEDS_MANUAL_FIX);
  }

  @Test
  @DisplayName("无变化时差异为空")
  void noChanges() {
    ModelSnapshot snapshot = ModelSnapshot.of(Map.of("Customer", Map.of("name", "string")));

    assertThat(ModelDiff.between(snapshot, snapshot).changes()).isEmpty();
    assertThat(ModelDiff.between(snapshot, snapshot).hasBreakingChanges()).isFalse();
  }

  @Test
  @DisplayName("影响分析列出全部引用方并逐个标注兼容性")
  void impactAnalysisListsAllDependents() {
    ModelSnapshot before = ModelSnapshot.of(Map.of(
        "Customer", Map.of("credit_level", "string")));
    ModelSnapshot after = ModelSnapshot.of(Map.of(
        "Customer", Map.of("credit_level", "integer")));

    DependencyGraph graph = new DependencyGraph()
        .add("Customer.credit_level", DependencyKind.AGENT, "CreditAgent")
        .add("Customer.credit_level", DependencyKind.ACTION, "AssignCreditLimit")
        .add("Customer.credit_level", DependencyKind.RULE, "HighValueCustomerRule")
        .add("Customer.credit_level", DependencyKind.MAPPING, "crm.customer.credit");

    ImpactReport report = ImpactAnalysis.analyze(ModelDiff.between(before, after), graph);

    assertThat(report.items()).hasSize(4);
    assertThat(report.items()).extracting(item -> item.dependent().name())
        .containsExactly("CreditAgent", "AssignCreditLimit", "HighValueCustomerRule",
            "crm.customer.credit");
    assertThat(report.items()).allSatisfy(item ->
        assertThat(item.compatibility()).isEqualTo(Compatibility.NEEDS_MANUAL_FIX));
    assertThat(report.requiresManualReview()).isTrue();
  }

  @Test
  @DisplayName("只列出受影响属性的引用方，不误伤无关依赖")
  void impactIsScopedToChangedProperty() {
    ModelSnapshot before = ModelSnapshot.of(Map.of(
        "Customer", Map.of("credit_level", "string", "name", "string")));
    ModelSnapshot after = ModelSnapshot.of(Map.of(
        "Customer", Map.of("credit_level", "integer", "name", "string")));

    DependencyGraph graph = new DependencyGraph()
        .add("Customer.credit_level", DependencyKind.AGENT, "CreditAgent")
        .add("Customer.name", DependencyKind.AGENT, "NameAgent");

    ImpactReport report = ImpactAnalysis.analyze(ModelDiff.between(before, after), graph);

    assertThat(report.items()).extracting(item -> item.dependent().name())
        .containsExactly("CreditAgent");
  }

  @Test
  @DisplayName("兼容变更的影响项也标注为自动兼容")
  void compatibleChangeStillListed() {
    ModelSnapshot before = ModelSnapshot.of(Map.of("Customer", Map.of("name", "string")));
    ModelSnapshot after = ModelSnapshot.of(Map.of("Customer", Map.of("name", "string",
        "creditScore", "integer")));

    DependencyGraph graph = new DependencyGraph()
        .add("Customer.creditScore", DependencyKind.AGENT, "CreditAgent");

    ImpactReport report = ImpactAnalysis.analyze(ModelDiff.between(before, after), graph);

    assertThat(report.items()).hasSize(1);
    assertThat(report.items().get(0).compatibility()).isEqualTo(Compatibility.COMPATIBLE);
    assertThat(report.requiresManualReview()).isFalse();
  }

  @Test
  @DisplayName("依赖图按属性查询引用方")
  void dependencyGraphLookup() {
    DependencyGraph graph = new DependencyGraph()
        .add("Customer.name", DependencyKind.MAPPING, "crm.name")
        .add("Customer.name", DependencyKind.AGENT, "NameAgent");

    assertThat(graph.dependentsOf("Customer.name"))
        .extracting(Dependent::name)
        .containsExactly("crm.name", "NameAgent");
    assertThat(graph.dependentsOf("Customer.unknown")).isEmpty();
  }

  @Test
  @DisplayName("受影响的变更可以被单独筛出")
  void breakingChangesCanBeFiltered() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("a", "string", "b", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of("a", "string", "b", "integer"))));

    assertThat(diff.breakingChanges()).hasSize(1);
    assertThat(diff.breakingChanges().get(0).describe()).contains("b");
  }

  @Test
  @DisplayName("新增对象类型也纳入差异")
  void addedObjectType() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of()),
        ModelSnapshot.of(Map.of("Order", Map.of("amount", "decimal"))));

    assertThat(diff.changes()).hasSize(1);
    assertThat(diff.changes().get(0).objectType()).isEqualTo("Order");
  }

  @Test
  @DisplayName("变更列表稳定有序，便于比对与审计")
  void changesAreDeterministic() {
    ModelDiff diff = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("z", "string", "a", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of("z", "integer", "a", "integer"))));

    List<String> first = diff.changes().stream().map(Change::describe).toList();
    List<String> second = ModelDiff.between(
        ModelSnapshot.of(Map.of("Customer", Map.of("z", "string", "a", "string"))),
        ModelSnapshot.of(Map.of("Customer", Map.of("z", "integer", "a", "integer"))))
        .changes().stream().map(Change::describe).toList();

    assertThat(first).isEqualTo(second);
  }
}
