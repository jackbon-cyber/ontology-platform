package com.example.border.ontology.model;

import com.example.border.ontology.reference.EventCatalog;
import com.example.border.ontology.reference.IamRoles;
import com.example.border.ontology.reference.MdmObjectTypes;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 本体快照。
 *
 * <p>{@code mdm} / {@code events} / {@code iam} 是从 {@code _reference/} 加载的三份冻结参考。
 * 它们**不再允许为 null** —— 本体没有冻结参考就无法做一致性校验，加载期直接失败。
 *
 * <p>所有 Map 字段都保持 YAML 声明顺序（{@link LinkedHashMap} + {@link Collections#unmodifiableMap}），
 * 以保证生成物在不同 JVM 进程间顺序稳定。
 */
public record Ontology(
    String id,
    String version,
    String domain,
    Map<String, ObjectTypeDef> objectTypes,
    Map<String, PropertyDef> sharedProperties,
    Map<String, LinkTypeDef> linkTypes,
    Map<String, ActionTypeDef> actionTypes,
    Map<String, FunctionDef> functions,
    List<RoleDef> roles,
    MdmObjectTypes mdm,
    EventCatalog events,
    IamRoles iam,
    OntologySources sources,
    List<MetricDef> metrics) {

  /**
   * 兼容旧调用点的构造器。
   *
   * <p>ADR-001 要求元模型只增不改：新增的 {@code metrics} 放在末尾并给默认值，
   * 这样既有调用方（loader、生成器、测试）无需修改即可继续编译。
   *
   * @param id            本体标识
   * @param version       版本
   * @param domain        业务领域
   * @param objectTypes   对象类型
   * @param sharedProperties 共享属性
   * @param linkTypes     关系类型
   * @param actionTypes   动作类型
   * @param functions     函数定义
   * @param roles         角色
   * @param mdm           冻结的对象类型参考
   * @param events        冻结的事件目录
   * @param iam           冻结的角色参考
   * @param sources       来源定义
   */
  public Ontology(
      String id,
      String version,
      String domain,
      Map<String, ObjectTypeDef> objectTypes,
      Map<String, PropertyDef> sharedProperties,
      Map<String, LinkTypeDef> linkTypes,
      Map<String, ActionTypeDef> actionTypes,
      Map<String, FunctionDef> functions,
      List<RoleDef> roles,
      MdmObjectTypes mdm,
      EventCatalog events,
      IamRoles iam,
      OntologySources sources) {
    this(id, version, domain, objectTypes, sharedProperties, linkTypes, actionTypes,
        functions, roles, mdm, events, iam, sources, List.of());
  }

  public Ontology {
    objectTypes = copyOrdered(objectTypes);
    sharedProperties = copyOrdered(sharedProperties);
    linkTypes = copyOrdered(linkTypes);
    actionTypes = copyOrdered(actionTypes);
    functions = copyOrdered(functions);
    roles = roles == null ? List.of() : List.copyOf(roles);
    metrics = metrics == null ? List.of() : List.copyOf(metrics);
  }

  private static <V> Map<String, V> copyOrdered(Map<String, V> source) {
    if (source == null || source.isEmpty()) {
      return Map.of();
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(source));
  }
}
