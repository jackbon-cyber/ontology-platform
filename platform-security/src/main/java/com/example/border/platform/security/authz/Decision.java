package com.example.border.platform.security.authz;

import java.util.List;
import java.util.Set;

/**
 * 权限判定结果。
 *
 * @param allowed 是否允许
 * @param denyingLayer 拒绝层（RBAC/ABAC/REBAC），允许时为 null
 * @param message 可解释信息：只含对象标识与所需权限，不含字段值
 * @param maskedAttributes 被遮蔽的字段
 * @param fields 允许访问的字段
 */
public record Decision(
    boolean allowed,
    String denyingLayer,
    String message,
    Set<String> maskedAttributes,
    List<String> fields) {
}
