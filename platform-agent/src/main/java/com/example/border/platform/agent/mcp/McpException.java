package com.example.border.platform.agent.mcp;

/** MCP 调用失败。 */
public class McpException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public McpException(String message) {
    super(message);
  }
}
