package com.example.border.platform.integration.connector;

/** 连接器操作失败。 */
public class ConnectorException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ConnectorException(String message) {
    super(message);
  }

  public ConnectorException(String message, Throwable cause) {
    super(message, cause);
  }
}
