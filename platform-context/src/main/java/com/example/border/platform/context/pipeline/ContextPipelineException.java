package com.example.border.platform.context.pipeline;

/** 上下文构建失败。 */
public class ContextPipelineException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ContextPipelineException(String message) {
    super(message);
  }
}
