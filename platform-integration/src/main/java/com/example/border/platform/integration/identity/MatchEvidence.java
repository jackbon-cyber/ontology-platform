package com.example.border.platform.integration.identity;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 匹配证据：各字段的相似度。
 *
 * <p>证据要能被人工看懂，所以保留「字段 → 分数」而不是只给一个总分：
 * 合并决策被质疑时，需要回答「凭什么认为这是同一个人」。
 *
 * @param scores 字段名 → 相似度（0..1）
 */
public record MatchEvidence(Map<String, Double> scores) {

  /** 自动合并的置信度门槛。 */
  public static final double AUTO_MERGE_THRESHOLD = 0.99;

  public MatchEvidence {
    Map<String, Double> copy = new LinkedHashMap<>();
    if (scores != null) {
      scores.forEach((field, score) -> {
        if (score < 0 || score > 1) {
          throw new IllegalArgumentException("相似度必须在 0..1 之间: " + field + "=" + score);
        }
        copy.put(field, score);
      });
    }
    scores = java.util.Collections.unmodifiableMap(copy);
  }

  public static MatchEvidence of(Map<String, Double> scores) {
    return new MatchEvidence(scores);
  }

  /**
   * 综合置信度：各字段相似度的算术平均。
   *
   * <p>用平均而不是最小或最大：单字段完全一致不足以判定同一实体，
   * 单字段不匹配也不必然否证（数据脏是常态）。平均给出可解释的中间值，
   * 最终是否自动合并仍由门槛决定。
   */
  public double confidence() {
    if (scores.isEmpty()) {
      return 0.0;
    }
    return scores.values().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
  }

  /** 是否达到自动合并门槛。 */
  public boolean isConclusive() {
    return confidence() >= AUTO_MERGE_THRESHOLD;
  }

  /** 可读描述。 */
  public String describe() {
    StringBuilder builder = new StringBuilder("置信度 ")
        .append(String.format(java.util.Locale.ROOT, "%.2f", confidence()))
        .append("，依据: ");
    scores.forEach((field, score) -> builder
        .append(field).append("=")
        .append(String.format(java.util.Locale.ROOT, "%.2f", score)).append(" "));
    return builder.toString().trim();
  }
}
