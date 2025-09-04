package com.seocho507.gateway.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSession {

    private String sessionId;
    private String userId;
    private String email;
    private String name;
    private String picture;
    private String authProvider;
    private String authType;
    private List<String> roles;
    private Map<String, Object> additionalAttributes;
    private Instant createdAt;
    private Instant lastAccessedAt;
    private Instant expiresAt;
    private boolean active;

    public boolean isExpired() {
        return expiresAt != null && Instant.now().isAfter(expiresAt);
    }

    public void updateLastAccessed() {
        this.lastAccessedAt = Instant.now();
    }

    public long getTimeToLiveSeconds() {
        if (expiresAt == null) {
            return -1;
        }
        return expiresAt.getEpochSecond() - Instant.now().getEpochSecond();
    }
}