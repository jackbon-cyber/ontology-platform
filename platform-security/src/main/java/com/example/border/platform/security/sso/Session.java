package com.example.border.platform.security.sso;

import java.time.Instant;
import java.util.Map;

/** SSO 会话。 */
public record Session(
    String token, String userId, String workspaceId, String role, String provider,
    Instant expiresAt) {
}
