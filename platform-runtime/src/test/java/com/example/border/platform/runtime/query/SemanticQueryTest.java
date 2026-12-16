package com.example.border.platform.runtime.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import com.example.border.platform.model.WorkspaceId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 语义查询 DSL：解析、类型校验、执行。
 *
 * <p>规格要求「以业务对象而非库表表达」，且验收点包括：
 * 非法属性在访问数据源之前被拒绝；返回字段为本体属性名而非列名。
 */
class SemanticQueryTest {

  private static final WorkspaceId WORKSPACE = WorkspaceId.of("ws-a");

  private ObjectInstanceStore objects;
  private OntologyMetadata metadata;
  private SemanticQueryExecutor executor;

  @BeforeEach
  void setUp() {
    objects = new ObjectInstanceStore();
    metadata = new OntologyMetadata();
    metadata.registerObjectType("Customer", Map.of(
        "name", "string",
        "creditLevel", "string",
        "age", "integer"));
    metadata.registerObjectType("Order", Map.of(
        "amount", "decimal",
        "status", "string"));

    objects.save(WORKSPACE, new ObjectInstance("c-1", "Customer",
        Map.of("name", "张三", "creditLevel", "A", "age", 30), 1));
    objects.save(WORKSPACE, new ObjectInstance("c-2", "Customer",
        Map.of("name", "李四", "creditLevel", "B", "age", 17), 1));
    objects.save(WORKSPACE, new ObjectInstance("c-3", "Customer",
        Map.of("name", "王五", "creditLevel", "A", "age", 45), 1));

    executor = new SemanticQueryExecutor(objects, metadata);
  }

  @Test
  @DisplayName("简单查询返回本体的对象类型与属性名")
  void selectsByObjectType() {
    QueryResult result = executor.execute(WORKSPACE, "从 Customer 查询 name, creditLevel");

    assertThat(result.rows()).hasSize(3);
    assertThat(result.rows().get(0)).containsOnlyKeys("name", "creditLevel");
    assertThat(result.rows().get(0)).containsEntry("name", "张三");
  }

  @Test
  @DisplayName("非法属性在访问数据源前被拒绝")
  void unknownPropertyIsRejectedBeforeTouchingStore() {
    // 用一个一访问就爆炸的存储来证明「根本没去查数据」。
    ObjectInstanceStore exploding = new ObjectInstanceStore() {
      @Override
      public List<ObjectInstance> listByType(WorkspaceId workspace, String objectType) {
        throw new AssertionError("不应访问数据源");
      }
    };
    SemanticQueryExecutor guarded = new SemanticQueryExecutor(exploding, metadata);

    assertThatThrownBy(() -> guarded.execute(WORKSPACE, "从 Customer 查询 noSuchField"))
        .isInstanceOf(QueryValidationException.class)
        .hasMessageContaining("noSuchField")
        .hasMessageContaining("Customer");
  }

  @Test
  @DisplayName("过滤条件支持比较运算")
  void filtersWithComparison() {
    QueryResult result =
        executor.execute(WORKSPACE, "从 Customer 查询 name 当 creditLevel = 'A'");

    assertThat(result.rows()).extracting(row -> row.get("name"))
        .containsExactly("张三", "王五");
  }

  @Test
  @DisplayName("过滤条件支持数值比较与逻辑组合")
  void filtersWithNumericAndLogical() {
    QueryResult result =
        executor.execute(WORKSPACE, "从 Customer 查询 name 当 age > 18 且 creditLevel = 'A'");

    assertThat(result.rows()).extracting(row -> row.get("name")).containsExactly("张三", "王五");
  }

  @Test
  @DisplayName("支持排序与行数上限")
  void orderAndLimit() {
    QueryResult result =
        executor.execute(WORKSPACE, "从 Customer 查询 name 排序 age 倒序 最多 2 条");

    assertThat(result.rows()).extracting(row -> row.get("name")).containsExactly("王五", "张三");
  }

  @Test
  @DisplayName("未知对象类型被拒绝并列出已知类型")
  void unknownObjectTypeIsRejected() {
    assertThatThrownBy(() -> executor.execute(WORKSPACE, "从 NoSuchType 查询 name"))
        .isInstanceOf(QueryValidationException.class)
        .hasMessageContaining("NoSuchType")
        .hasMessageContaining("Customer");
  }

  @Test
  @DisplayName("无法解析的语句给出明确错误而不是空结果")
  void malformedQueryIsRejected() {
    assertThatThrownBy(() -> executor.execute(WORKSPACE, "给我看看客户"))
        .isInstanceOf(QueryValidationException.class);
  }

  @Test
  @DisplayName("查询计划在执行前即可生成，便于审计")
  void planIsInspectable() {
    QueryPlan plan = executor.plan(WORKSPACE, "从 Customer 查询 name 当 creditLevel = 'A'");

    assertThat(plan.objectType()).isEqualTo("Customer");
    assertThat(plan.projectedProperties()).containsExactly("name");
    assertThat(plan.filters()).hasSize(1);
  }

  @Test
  @DisplayName("Workspace 隔离：查不到别的 Workspace 的数据")
  void workspaceIsolated() {
    QueryResult result =
        executor.execute(WorkspaceId.of("ws-b"), "从 Customer 查询 name");

    assertThat(result.rows()).isEmpty();
  }
}
