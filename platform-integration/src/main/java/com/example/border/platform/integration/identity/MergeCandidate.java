package com.example.border.platform.integration.identity;

/**
 * 一条待确认的合并候选。
 *
 * @param objectType   对象类型
 * @param targetId     目标内部标识
 * @param sourceId     来源内部标识
 * @param identity     触发候选的外部标识
 * @param evidence     匹配证据
 * @param autoMerged   是否已自动合并
 */
public record MergeCandidate(
    String objectType,
    String targetId,
    String sourceId,
    ExternalIdentity identity,
    MatchEvidence evidence,
    boolean autoMerged) {

  /** 可读描述，直接展示在人工确认队列里。 */
  public String describe() {
    return objectType + " 合并候选 " + targetId + " ← " + sourceId
        + "（来自 " + identity.describe() + "）；" + evidence.describe();
  }

  /** 综合置信度。 */
  public double confidence() {
    return evidence.confidence();
  }
}
