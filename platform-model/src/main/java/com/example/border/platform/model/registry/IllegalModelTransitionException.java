package com.example.border.platform.model.registry;

/** 模型状态跳转非法。 */
public class IllegalModelTransitionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public IllegalModelTransitionException(String message) {
    super(message);
  }
}
