package com.example.border.platform.model;

/**
 * Workspace 的稳定标识。
 *
 * <p>之所以用值对象而不是裸 {@code String}：隔离条件会出现在仓储、缓存键、异步任务载荷
 * 和日志上下文里，裸字符串最容易在某处被漏掉或拼错，而类型化之后编译器会替你盯着。
 */
public record WorkspaceId(String value) {

  private static final int MAX_LENGTH = 128;

  public WorkspaceId {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Workspace 标识不能为空");
    }
    if (value.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("Workspace 标识过长，上限 " + MAX_LENGTH);
    }
  }

  /**
   * 创建 Workspace 标识。
   *
   * @param value 非空的标识值
   * @return 标识对象
   * @throws IllegalArgumentException 当值为空或过长
   */
  public static WorkspaceId of(String value) {
    return new WorkspaceId(value);
  }

  @Override
  public String toString() {
    return value;
  }
}
