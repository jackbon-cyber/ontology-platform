package com.example.border.platform.model.registry;

/**
 * 请求的模型版本不能对外服务。
 *
 * <p>错误信息刻意带上「当前状态」与「可选版本列表」：规格要求错误必须指明
 * 当前状态与可选版本，否则调用方只能靠猜。
 */
public class ModelNotServableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ModelNotServableException(String message) {
    super(message);
  }
}
