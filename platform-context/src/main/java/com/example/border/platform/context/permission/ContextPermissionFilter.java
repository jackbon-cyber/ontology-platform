package com.example.border.platform.context.permission;

import com.example.border.platform.context.pipeline.ContextEvidence;
import com.example.border.platform.context.pipeline.ContextObject;
import com.example.border.platform.context.pipeline.ContextPackage;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 上下文权限过滤：用户权限 ∩ Agent 权限。
 *
 * <p>过滤发生在构建过程中，对象与证据一起过滤：
 * 只过滤对象却留下 evidence，等于把无权对象的数据从后门泄漏出去。
 */
public class ContextPermissionFilter {

  /**
   * 过滤上下文包。
   *
   * @param source 原包
   * @param userPermissions 用户可访问对象类型
   * @param agentPermissions Agent 可访问对象类型
   * @return 过滤后的包
   */
  public ContextPackage filter(
      ContextPackage source, Set<String> userPermissions, Set<String> agentPermissions) {
    Set<String> effective = new java.util.LinkedHashSet<>(userPermissions);
    effective.retainAll(agentPermissions);

    List<ContextObject> objects = new ArrayList<>();
    for (ContextObject object : source.objects()) {
      if (effective.contains(object.objectType())) {
        objects.add(object);
      }
    }
    List<ContextEvidence> evidence = new ArrayList<>();
    for (ContextEvidence item : source.evidence()) {
      // 规则/指标证据不含对象数据，不属于权限过滤范围；只有对象来源证据才过滤。
      boolean objectEvidence = item.source() != null && item.source().contains(":")
          && !item.source().startsWith("Rule:");
      boolean allowed = item.source() != null
          && (!objectEvidence
              || effective.stream().anyMatch(type -> item.source().startsWith(type + ":")));
      if (allowed) {
        evidence.add(item);
      }
    }
    return new ContextPackage(
        source.workspaceId(), source.stages(), source.modelVersion(), source.generatedAt(),
        objects, List.copyOf(source.rules()), evidence);
  }
}
