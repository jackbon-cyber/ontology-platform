package com.example.border.platform.context.pipeline;

import java.time.Instant;
import java.util.List;

/**
 * 上下文包。
 *
 * @param workspaceId Workspace
 * @param stages 执行过的阶段
 * @param modelVersion 模型版本
 * @param generatedAt 生成时间
 * @param objects 对象子集
 * @param rules 规则子集
 * @param evidence 证据链
 */
public record ContextPackage(
    String workspaceId,
    List<String> stages,
    String modelVersion,
    Instant generatedAt,
    List<ContextObject> objects,
    List<String> rules,
    List<ContextEvidence> evidence) {
}
