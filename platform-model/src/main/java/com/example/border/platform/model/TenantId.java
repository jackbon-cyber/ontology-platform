package com.example.border.platform.model;

/**
 * 租户稳定标识。
 *
 * <p>与 Workspace 一样使用值对象，避免租户标识在缓存键、任务载荷、SQL 上下文里以裸字符串散落。
 *
 * @param value 租户标识
 */
public record TenantId(String value) {

  private static final int MAX_LENGTH = 128;

  public TenantId {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("租户标识不能为空");
    }
    if (value.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("租户标识过长，上限 " + MAX_LENGTH);
    }
  }

  /** 创建租户标识。 */
  public static TenantId of(String value) {
    return new TenantId(value);
  }

  @Override
  public String toString() {
    return value;
  }
}
