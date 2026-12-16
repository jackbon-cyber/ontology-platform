package com.example.border.platform.logic.metric;

/** 指标计算失败。 */
public class MetricException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public MetricException(String message) {
    super(message);
  }

  public MetricException(String message, Throwable cause) {
    super(message, cause);
  }
}
