package com.example.border.platform.security.audit;

import java.time.Instant;
import java.util.Objects;

/**
 * 审计记录。
 *
 * @param id 记录 id
 * @param action 动作
 * @param operator 操作人
 * @param timestamp 时间
 * @param previousHash 前序记录哈希
 */
public record AuditEntry(
    String id, String action, String operator, Instant timestamp, String previousHash) {
}
