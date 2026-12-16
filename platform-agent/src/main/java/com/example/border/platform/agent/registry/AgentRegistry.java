package com.example.border.platform.agent.registry;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Agent 注册中心。
 *
 * <p>新 Agent 权限为空（默认拒绝）；授权显式追加；Workspace 是硬边界，
 * 即使同一 Agent 也不能跨 Workspace 读数据。
 */
public class AgentRegistry {

  private final Map<String, AgentDefinition> agents = new LinkedHashMap<>();

  /**
   * 注册 Agent；重复注册返回已有定义（幂等）。
   *
   * @param id Agent id
   * @param workspaceId 所属 Workspace
   * @return Agent 定义
   */
  public AgentDefinition register(String id, String workspaceId) {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("Agent id 不能为空");
    }
    return agents.computeIfAbsent(id,
        ignored -> new AgentDefinition(id, workspaceId, java.util.Set.of(), java.util.Set.of()));
  }

  /** 授予对象类型访问。 */
  public void grantObjectAccess(String id, String objectType) {
    AgentDefinition current = require(id);
    agents.put(id, current.withObjectType(objectType));
  }

  /** 授予动作执行。 */
  public void grantAction(String id, String action) {
    AgentDefinition current = require(id);
    agents.put(id, current.withAction(action));
  }

  /** 是否可读。 */
  public boolean canRead(String id, String objectType) {
    return require(id).allowedObjectTypes().contains(objectType);
  }

  /** 校验读权限，失败时抛异常。 */
  public void requireRead(String id, String objectType) {
    requireRead(id, objectType, require(id).workspaceId());
  }

  /** 校验指定 Workspace 的读权限。 */
  public void requireRead(String id, String objectType, String workspaceId) {
    AgentDefinition agent = require(id);
    if (!agent.workspaceId().equals(workspaceId)) {
      throw new AgentAuthorizationException(
          "Agent " + id + " 无权访问 Workspace " + workspaceId);
    }
    if (!agent.allowedObjectTypes().contains(objectType)) {
      throw new AgentAuthorizationException(
          "Agent " + id + " 无权读取对象类型 " + objectType);
    }
  }

  /** 是否可执行动作。 */
  public boolean canExecute(String id, String action) {
    return require(id).allowedActions().contains(action);
  }

  private AgentDefinition require(String id) {
    AgentDefinition agent = agents.get(id);
    if (agent == null) {
      throw new AgentAuthorizationException("未注册的 Agent: " + id);
    }
    return agent;
  }
}
