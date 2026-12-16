package com.example.border.platform.security.sso;

/** SSO 失败。 */
public class SsoException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public SsoException(String message) {
    super(message);
  }
}
