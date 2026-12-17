package com.example.border.platform.model.persistence;

/**
 * 持久化失败。
 *
 * <p>继承 {@link RuntimeException}：仓储层无法有意义地处理数据库故障，
 * 强制调用方到处声明 checked 异常只会产生吞异常的 catch 块。
 */
public class PersistenceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public PersistenceException(String message) {
    super(message);
  }

  public PersistenceException(String message, Throwable cause) {
    super(message, cause);
  }
}
