package com.example.border.platform.security.audit;

/** 试图篡改审计记录。 */
public class AuditTamperException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public AuditTamperException(String message) {
    super(message);
  }
}
