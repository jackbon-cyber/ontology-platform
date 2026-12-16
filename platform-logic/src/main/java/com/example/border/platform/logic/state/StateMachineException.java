package com.example.border.platform.logic.state;

/** 状态机执行失败。 */
public class StateMachineException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public StateMachineException(String message) {
    super(message);
  }
}
