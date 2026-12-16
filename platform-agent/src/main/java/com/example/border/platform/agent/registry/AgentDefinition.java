package com.example.border.platform.agent.registry;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Agent 定义。
 *
 * @param id Agent id
 * @param workspaceId 所属 Workspace
 * @param allowedObjectTypes 可访问对象类型
 * @param allowedActions 可执行动作
 */
public record AgentDefinition(
    String id,
    String workspaceId,
    Set<String> allowedObjectTypes,
    Set<String> allowedActions) {

  public AgentDefinition {
    allowedObjectTypes = allowedObjectTypes == null
        ? Set.of() : Set.copyOf(allowedObjectTypes);
    allowedActions = allowedActions == null ? Set.of() : Set.copyOf(allowedActions);
  }

  /** 授予对象类型访问。 */
  public AgentDefinition withObjectType(String objectType) {
    Set<String> updated = new LinkedHashSet<>(allowedObjectTypes);
    updated.add(objectType);
    return new AgentDefinition(id, workspaceId, updated, allowedActions);
  }

  /** 授予动作执行。 */
  public AgentDefinition withAction(String action) {
    Set<String> updated = new LinkedHashSet<>(allowedActions);
    updated.add(action);
    return new AgentDefinition(id, workspaceId, allowedObjectTypes, updated);
  }
}
