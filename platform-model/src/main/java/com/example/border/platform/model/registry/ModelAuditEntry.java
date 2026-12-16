package com.example.border.platform.model.registry;

import com.example.border.platform.model.WorkspaceId;
import java.time.Instant;

/**
 * 一次模型状态转换的审计记录。
 *
 * <p>规格要求「每次状态转换写入审计」。记录里必须同时有 from 与 to：
 * 只有「当前是 X」的日志无法回答「是谁从哪一步推上来的」，
 * 出问题时也就无法判断是哪一跳引入的。
 *
 * @param workspace 所属 Workspace
 * @param version   模型版本号
 * @param from      原状态
 * @param to        目标状态
 * @param operator  操作者
 * @param at        发生时间
 * @param reason    操作说明
 */
public record ModelAuditEntry(
    WorkspaceId workspace,
    String version,
    ModelLifecycleState from,
    ModelLifecycleState to,
    String operator,
    Instant at,
    String reason) {

  public ModelAuditEntry {
    if (workspace == null || version == null || from == null || to == null) {
      throw new IllegalArgumentException("审计记录缺少必要字段");
    }
    at = at == null ? Instant.now() : at;
    operator = operator == null || operator.isBlank() ? "system" : operator;
  }
}
