package com.example.border.platform.logic.rule;

/** 规则定义非法。 */
public class RuleDefinitionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public RuleDefinitionException(String message) {
    super(message);
  }

  public RuleDefinitionException(String message, Throwable cause) {
    super(message, cause);
  }
}
