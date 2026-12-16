package com.example.border.platform.model.registry;

import com.example.border.platform.model.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 模型版本仓库的内存实现。
 *
 * <p>V1.0 先用内存实现把不变量钉住（不可变快照、只服务 RUNTIME、可回滚、
 * Workspace 隔离），持久化实现随后替换，接口不变。
 *
 * <p><b>Workspace 隔离</b>：所有状态都按 {@link WorkspaceId} 分桶，
 * 任意查询先取当前 Workspace 的桶，天然不会跨租户。
 */
public class InMemoryModelRegistry {

  /** 每个 Workspace 的版本表，保持注册顺序。 */
  private final Map<WorkspaceId, Map<String, ModelVersion>> versionsByWorkspace =
      new LinkedHashMap<>();

  /** 每个 Workspace 当前正在服务的版本号。 */
  private final Map<WorkspaceId, String> servableByWorkspace = new LinkedHashMap<>();

  /** 每个 Workspace 各版本的状态。 */
  private final Map<WorkspaceId, Map<String, ModelLifecycleState>> statesByWorkspace =
      new LinkedHashMap<>();

  /** 状态转换审计流水，只在 Workspace 内可见。 */
  private final List<ModelAuditEntry> auditLog = new ArrayList<>();

  /**
   * 注册一个新版本，初始状态为 {@link ModelLifecycleState#DRAFT}。
   *
   * @param workspace 所属 Workspace
   * @param version   版本号
   * @param content   模型内容
   * @return 生成的不可变快照
   * @throws IllegalArgumentException 同一 Workspace 内版本号重复
   */
  public ModelVersion register(WorkspaceId workspace, String version, Map<String, String> content) {
    Map<String, ModelVersion> versions =
        versionsByWorkspace.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
    if (versions.containsKey(version)) {
      throw new IllegalArgumentException("版本已存在: " + version);
    }
    ModelVersion snapshot = new ModelVersion(workspace, version, content);
    versions.put(version, snapshot);
    statesByWorkspace
        .computeIfAbsent(workspace, key -> new LinkedHashMap<>())
        .put(version, ModelLifecycleState.DRAFT);
    return snapshot;
  }

  /**
   * 按状态机推进某版本。
   *
   * <p>到达 {@link ModelLifecycleState#RUNTIME} 时，该版本成为当前服务版本。
   *
   * @param workspace 所属 Workspace
   * @param version   版本号
   * @param target    目标状态
   * @throws IllegalArgumentException 版本不存在
   * @throws IllegalModelTransitionException 跳转非法
   */
  public void transition(WorkspaceId workspace, String version, ModelLifecycleState target) {
    transition(workspace, version, target, "system", null);
  }

  /**
   * 按状态机推进某版本，并记录审计信息。
   *
   * <p>操作者与原因作为参数传入，而不是存在字段里：注册表是共享单例，
   * 用可变字段会让并发请求互相覆盖对方的审计信息。
   *
   * @param workspace 所属 Workspace
   * @param version   版本号
   * @param target    目标状态
   * @param operator  操作者
   * @param reason    操作说明
   * @throws IllegalArgumentException 版本不存在
   * @throws IllegalModelTransitionException 跳转非法
   */
  public void transition(
      WorkspaceId workspace,
      String version,
      ModelLifecycleState target,
      String operator,
      String reason) {
    ModelLifecycleState current = stateOf(workspace, version);
    current.requireTransitionTo(target);
    statesByWorkspace.get(workspace).put(version, target);
    if (target.servable()) {
      servableByWorkspace.put(workspace, version);
    }
    // 审计在状态落定之后写入：记录的是「已发生」而不是「打算发生」。
    auditLog.add(new ModelAuditEntry(
        workspace, version, current, target, operator, Instant.now(), reason));
  }

  /** 某 Workspace 的全部审计记录，按发生顺序。 */
  public List<ModelAuditEntry> auditTrail(WorkspaceId workspace) {
    return auditLog.stream()
        .filter(entry -> entry.workspace().equals(workspace))
        .toList();
  }

  /** 某版本的全部审计记录。 */
  public List<ModelAuditEntry> auditTrail(WorkspaceId workspace, String version) {
    return auditTrail(workspace).stream()
        .filter(entry -> entry.version().equals(version))
        .toList();
  }

  /**
   * 回滚到历史版本。
   *
   * <p>回滚是「把服务指针切回旧版本」，不改动任何快照内容，
   * 因此正在进行的请求手里的旧快照依然有效。
   *
   * @param workspace 所属 Workspace
   * @param version   目标历史版本
   * @throws IllegalArgumentException 版本不存在
   */
  public void rollback(WorkspaceId workspace, String version) {
    if (!versionsByWorkspace.getOrDefault(workspace, Map.of()).containsKey(version)) {
      throw new IllegalArgumentException("版本不存在: " + version);
    }
    servableByWorkspace.put(workspace, version);
  }

  /** 当前服务版本；尚未有任何版本进入运行时则返回空。 */
  public Optional<ModelVersion> servable(WorkspaceId workspace) {
    String version = servableByWorkspace.get(workspace);
    if (version == null) {
      return Optional.empty();
    }
    return Optional.ofNullable(versionsByWorkspace.get(workspace).get(version));
  }

  /**
   * 取当前服务版本，没有则抛出带上下文的错误。
   *
   * @param workspace 所属 Workspace
   * @return 当前服务版本
   * @throws ModelNotServableException 没有可服务版本
   */
  public ModelVersion requireServable(WorkspaceId workspace) {
    Optional<ModelVersion> servable = servable(workspace);
    if (servable.isPresent()) {
      return servable.get();
    }
    List<String> available = versions(workspace);
    Map<String, ModelLifecycleState> states = statesByWorkspace.getOrDefault(workspace, Map.of());
    String detail = available.isEmpty()
        ? "该 Workspace 尚无任何模型版本"
        : "当前状态: " + states.get(available.get(available.size() - 1))
            + "，可选版本: " + available;
    throw new ModelNotServableException("没有处于 RUNTIME 的模型版本。" + detail);
  }

  /** 某 Workspace 的全部版本号，按注册顺序。 */
  public List<String> versions(WorkspaceId workspace) {
    return new ArrayList<>(versionsByWorkspace.getOrDefault(workspace, Map.of()).keySet());
  }

  private ModelLifecycleState stateOf(WorkspaceId workspace, String version) {
    Map<String, ModelLifecycleState> states = statesByWorkspace.get(workspace);
    if (states == null || !states.containsKey(version)) {
      throw new IllegalArgumentException("版本不存在: " + version);
    }
    return states.get(version);
  }
}
