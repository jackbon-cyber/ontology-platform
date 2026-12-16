package com.example.border.platform.runtime.temporal;

/** 时态数据冲突。 */
public class TemporalConflictException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public TemporalConflictException(String message) {
    super(message);
  }
}
