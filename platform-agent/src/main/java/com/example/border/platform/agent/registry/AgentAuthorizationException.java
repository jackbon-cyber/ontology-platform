package com.example.border.platform.agent.registry;

/** Agent 授权失败。 */
public class AgentAuthorizationException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public AgentAuthorizationException(String message) {
    super(message);
  }
}
