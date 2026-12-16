package com.example.border.platform.security.authz;

import java.util.Map;

/** 访问请求。 */
public record AccessRequest(
    String userId, String objectType, String action, Map<String, Object> attributes) {

  public AccessRequest {
    attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
  }
}
