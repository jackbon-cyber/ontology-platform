package com.example.border.platform.runtime.query;

import com.example.border.platform.model.WorkspaceId;
import com.example.border.platform.runtime.instance.ObjectInstance;
import com.example.border.platform.runtime.instance.ObjectInstanceStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 语义查询执行器。
 *
 * <p>执行链分四步，且顺序不可调换：
 * <ol>
 *   <li><b>解析</b>：DSL → AST；
 *   <li><b>校验</b>：对象类型与每个被引用的属性都必须存在于本体中；
 *   <li><b>计划</b>：生成可审计的 {@link QueryPlan}；
 *   <li><b>执行</b>：读取实例、过滤、排序、截断、投影。
 * </ol>
 *
 * <p><b>为什么校验必须在读数据之前</b>：规格的验收点是「非法属性在访问数据源前被拒绝」。
 * 若先取数再校验，一次拼错属性名就会拉全表，代价随数据量增长。
 */
public class SemanticQueryExecutor {

  private final ObjectInstanceStore objects;
  private final OntologyMetadata metadata;

  public SemanticQueryExecutor(ObjectInstanceStore objects, OntologyMetadata metadata) {
    this.objects = objects;
    this.metadata = metadata;
  }

  /** 仅解析并生成计划，不访问数据源。 */
  public QueryPlan plan(WorkspaceId workspace, String dsl) {
    SemanticQuery query = SemanticQueryParser.parse(dsl);
    validate(query);
    return toPlan(query);
  }

  /**
   * 执行查询。
   *
   * @param workspace 当前 Workspace
   * @param dsl       查询文本
   * @return 结果，列名为本体属性名
   * @throws QueryValidationException 语法或语义非法
   */
  public QueryResult execute(WorkspaceId workspace, String dsl) {
    SemanticQuery query = SemanticQueryParser.parse(dsl);
    validate(query);
    QueryPlan plan = toPlan(query);

    List<Map<String, Object>> rows = new ArrayList<>();
    for (ObjectInstance instance : objects.listByType(workspace, query.objectType())) {
      Map<String, Object> row = instance.properties();
      if (query.filter() == null || query.filter().test(row)) {
        rows.add(row);
      }
    }

    if (query.orderBy() != null) {
      rows.sort(comparatorFor(query.orderBy(), query.descending()));
    }

    if (query.limit() > 0 && rows.size() > query.limit()) {
      rows = new ArrayList<>(rows.subList(0, query.limit()));
    }

    List<String> columns = plan.projectedProperties();
    List<Map<String, Object>> projected = new ArrayList<>(rows.size());
    for (Map<String, Object> row : rows) {
      Map<String, Object> picked = new LinkedHashMap<>();
      for (String column : columns) {
        if (row.containsKey(column)) {
          picked.put(column, row.get(column));
        }
      }
      projected.add(picked);
    }
    return new QueryResult(query.objectType(), columns, projected);
  }

  /**
   * 校验对象类型与属性引用。
   *
   * @throws QueryValidationException 未知类型或未知属性
   */
  private void validate(SemanticQuery query) {
    if (!metadata.hasObjectType(query.objectType())) {
      throw new QueryValidationException(
          "未知的对象类型: " + query.objectType() + "，已知类型: " + metadata.objectTypes());
    }
    Set<String> referenced = new LinkedHashSet<>(query.projections());
    if (query.filter() != null) {
      referenced.addAll(query.filter().referencedProperties());
    }
    if (query.orderBy() != null) {
      referenced.add(query.orderBy());
    }
    for (String property : referenced) {
      if (!metadata.hasProperty(query.objectType(), property)) {
        throw new QueryValidationException(
            "对象类型 " + query.objectType() + " 上不存在属性: " + property
                + "，可选属性: " + metadata.properties(query.objectType()));
      }
    }
  }

  /**
   * 排序比较器。
   *
   * <p>属性值可能为 null（新增可选属性后的旧实例），统一排到最后，
   * 倒序时也保持在末尾，避免 null 因反转而跑到最前。
   */
  @SuppressWarnings({"unchecked", "rawtypes"})
  private Comparator<Map<String, Object>> comparatorFor(String property, boolean descending) {
    Comparator<Map<String, Object>> byValue = (left, right) -> {
      Object l = left.get(property);
      Object r = right.get(property);
      if (l == null && r == null) {
        return 0;
      }
      int compared = l == null ? 1 : r == null ? -1 : ((Comparable) l).compareTo(r);
      return descending ? -compared : compared;
    };
    return byValue;
  }

  private QueryPlan toPlan(SemanticQuery query) {    List<String> projected = query.projections().isEmpty()
        ? new ArrayList<>(metadata.properties(query.objectType()))
        : query.projections();
    List<String> filterDescriptions = new ArrayList<>();
    if (query.filter() != null) {
      filterDescriptions.add(query.filter().toString());
    }
    return new QueryPlan(
        query.objectType(),
        projected,
        filterDescriptions,
        query.orderBy(),
        query.descending(),
        query.limit());
  }
}
