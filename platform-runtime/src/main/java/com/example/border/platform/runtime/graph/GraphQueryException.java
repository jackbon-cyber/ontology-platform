package com.example.border.platform.runtime.graph;

/** 图查询非法或执行失败。 */
public class GraphQueryException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public GraphQueryException(String message) {
    super(message);
  }
}
