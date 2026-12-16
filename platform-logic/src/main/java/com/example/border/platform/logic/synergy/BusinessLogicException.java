package com.example.border.platform.logic.synergy;

/** 业务编排失败。 */
public class BusinessLogicException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public BusinessLogicException(String message) {
    super(message);
  }
}
