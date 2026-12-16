package com.example.border.platform.integration.mapping;

/**
 * 单个字段的映射结果。
 *
 * <p>刻意保留原始值：规格要求「遇到无法识别的值时记录为映射错误而非静默丢弃」，
 * 而一条只说「映射失败」的错误无法定位到具体数据行。
 *
 * @param value        转换后的值；失败时为 null
 * @param rawValue     原始值
 * @param error        错误说明；成功时为 null
 * @param usedDefault  是否使用了默认值
 * @param evidence     证据说明，例如「来源为空，已使用默认值」
 */
public record MappingOutcome(
    Object value, Object rawValue, String error, boolean usedDefault, String evidence) {

  /** 成功。 */
  public static MappingOutcome success(Object value, Object rawValue, String evidence) {
    return new MappingOutcome(value, rawValue, null, false, evidence);
  }

  /** 成功但用了默认值。 */
  public static MappingOutcome defaulted(Object value, Object rawValue) {
    return new MappingOutcome(value, rawValue, null, true, "来源为空，已使用默认值");
  }

  /** 失败。 */
  public static MappingOutcome failure(Object rawValue, String error) {
    return new MappingOutcome(null, rawValue, error, false, null);
  }

  /** 是否失败。 */
  public boolean failed() {
    return error != null;
  }
}
