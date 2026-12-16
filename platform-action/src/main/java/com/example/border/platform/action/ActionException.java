package com.example.border.platform.action;

/** Action 执行失败。 */
public class ActionException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ActionException(String message) {
    super(message);
  }

  public ActionException(String message, Throwable cause) {
    super(message, cause);
  }
}
