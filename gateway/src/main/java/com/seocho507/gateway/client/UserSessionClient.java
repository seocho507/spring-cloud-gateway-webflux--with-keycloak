package com.seocho507.gateway.client;

import com.seocho507.gateway.domain.UserSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Map;

/**
 * Client library for other microservices to interact with user sessions
 * This can be extracted to a separate library/module for sharing across services
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UserSessionClient {

    private final ReactiveRedisTemplate<String, Object> redisTemplate;
    private final WebClient webClient;

    @Value("${gateway.base-url:http://localhost:8080}")
    private String gatewayBaseUrl;

    private static final String SESSION_KEY_PREFIX = "user:session:";

    /**
     * Direct Redis access for better performance (requires Redis connection in microservice)
     */
    public Mono<UserSession> getSessionFromRedis(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.empty();
        }

        return redisTemplate.opsForValue()
                .get(SESSION_KEY_PREFIX + sessionId)
                .cast(UserSession.class)
                .filter(session -> !session.isExpired())
                .doOnNext(session -> log.debug("Retrieved session from Redis: {} for user: {}",
                        sessionId, session.getUserId()))
                .onErrorResume(error -> {
                    log.error("Error retrieving session from Redis: {}", sessionId, error);
                    return Mono.empty();
                });
    }

    /**
     * HTTP-based session validation (for services without Redis connection)
     */
    public Mono<UserSessionValidationResult> validateSessionViaHttp(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.just(UserSessionValidationResult.invalid("Session ID is required"));
        }

        return webClient.post()
                .uri(gatewayBaseUrl + "/session/validate")
                .bodyValue(Map.of("sessionId", sessionId))
                .retrieve()
                .bodyToMono(Map.class)
                .map(response -> {
                    Boolean valid = (Boolean) response.get("valid");
                    if (Boolean.TRUE.equals(valid)) {
                        return UserSessionValidationResult.builder()
                                .valid(true)
                                .userId((String) response.get("userId"))
                                .email((String) response.get("email"))
                                .name((String) response.get("name"))
                                .authProvider((String) response.get("authProvider"))
                                .roles((java.util.List<String>) response.get("roles"))
                                .build();
                    } else {
                        return UserSessionValidationResult.invalid((String) response.get("error"));
                    }
                })
                .timeout(Duration.ofSeconds(5))
                .onErrorResume(error -> {
                    log.error("Error validating session via HTTP: {}", sessionId, error);
                    return Mono.just(UserSessionValidationResult.invalid("Session validation failed"));
                });
    }

    /**
     * Get current user context from session
     */
    public Mono<UserContext> getCurrentUserContext(String sessionId) {
        return getSessionFromRedis(sessionId)
                .map(session -> UserContext.builder()
                        .sessionId(session.getSessionId())
                        .userId(session.getUserId())
                        .email(session.getEmail())
                        .name(session.getName())
                        .picture(session.getPicture())
                        .authProvider(session.getAuthProvider())
                        .authType(session.getAuthType())
                        .roles(session.getRoles())
                        .additionalAttributes(session.getAdditionalAttributes())
                        .build())
                .switchIfEmpty(validateSessionViaHttp(sessionId)
                        .filter(UserSessionValidationResult::isValid)
                        .map(result -> UserContext.builder()
                                .sessionId(sessionId)
                                .userId(result.getUserId())
                                .email(result.getEmail())
                                .name(result.getName())
                                .authProvider(result.getAuthProvider())
                                .roles(result.getRoles())
                                .build()));
    }

    /**
     * Extract session ID from various sources
     */
    public String extractSessionId(org.springframework.http.server.reactive.ServerHttpRequest request) {
        // Try header first
        String sessionHeader = request.getHeaders().getFirst("X-Session-ID");
        if (sessionHeader != null && !sessionHeader.trim().isEmpty()) {
            return sessionHeader;
        }

        // Try Authorization header (if contains session instead of Bearer token)
        String authHeader = request.getHeaders().getFirst("Authorization");
        if (authHeader != null && authHeader.startsWith("Session ")) {
            return authHeader.substring(8); // Remove "Session " prefix
        }

        // Try cookie
        String cookie = request.getHeaders().getFirst("Cookie");
        if (cookie != null) {
            return parseCookieValue(cookie, "SESSION_ID");
        }

        return null;
    }

    private String parseCookieValue(String cookie, String name) {
        String[] cookies = cookie.split(";");
        for (String c : cookies) {
            String[] keyValue = c.trim().split("=", 2);
            if (keyValue.length == 2 && name.equals(keyValue[0])) {
                return keyValue[1];
            }
        }
        return null;
    }

    /**
     * Validation result class
     */
    public static class UserSessionValidationResult {
        private boolean valid;
        private String userId;
        private String email;
        private String name;
        private String authProvider;
        private java.util.List<String> roles;
        private String error;

        public static UserSessionValidationResult invalid(String error) {
            UserSessionValidationResult result = new UserSessionValidationResult();
            result.valid = false;
            result.error = error;
            return result;
        }

        public static UserSessionValidationResultBuilder builder() {
            return new UserSessionValidationResultBuilder();
        }

        // Getters and builder class
        public boolean isValid() {
            return valid;
        }

        public String getUserId() {
            return userId;
        }

        public String getEmail() {
            return email;
        }

        public String getName() {
            return name;
        }

        public String getAuthProvider() {
            return authProvider;
        }

        public java.util.List<String> getRoles() {
            return roles;
        }

        public String getError() {
            return error;
        }

        public static class UserSessionValidationResultBuilder {
            private final UserSessionValidationResult result = new UserSessionValidationResult();

            public UserSessionValidationResultBuilder valid(boolean valid) {
                result.valid = valid;
                return this;
            }

            public UserSessionValidationResultBuilder userId(String userId) {
                result.userId = userId;
                return this;
            }

            public UserSessionValidationResultBuilder email(String email) {
                result.email = email;
                return this;
            }

            public UserSessionValidationResultBuilder name(String name) {
                result.name = name;
                return this;
            }

            public UserSessionValidationResultBuilder authProvider(String authProvider) {
                result.authProvider = authProvider;
                return this;
            }

            public UserSessionValidationResultBuilder roles(java.util.List<String> roles) {
                result.roles = roles;
                return this;
            }

            public UserSessionValidationResult build() {
                return result;
            }
        }
    }

    /**
     * User context class for microservices
     */
    public static class UserContext {
        private String sessionId;
        private String userId;
        private String email;
        private String name;
        private String picture;
        private String authProvider;
        private String authType;
        private java.util.List<String> roles;
        private Map<String, Object> additionalAttributes;

        public static UserContextBuilder builder() {
            return new UserContextBuilder();
        }

        // Getters
        public String getSessionId() {
            return sessionId;
        }

        public String getUserId() {
            return userId;
        }

        public String getEmail() {
            return email;
        }

        public String getName() {
            return name;
        }

        public String getPicture() {
            return picture;
        }

        public String getAuthProvider() {
            return authProvider;
        }

        public String getAuthType() {
            return authType;
        }

        public java.util.List<String> getRoles() {
            return roles;
        }

        public Map<String, Object> getAdditionalAttributes() {
            return additionalAttributes;
        }

        public static class UserContextBuilder {
            private final UserContext context = new UserContext();

            public UserContextBuilder sessionId(String sessionId) {
                context.sessionId = sessionId;
                return this;
            }

            public UserContextBuilder userId(String userId) {
                context.userId = userId;
                return this;
            }

            public UserContextBuilder email(String email) {
                context.email = email;
                return this;
            }

            public UserContextBuilder name(String name) {
                context.name = name;
                return this;
            }

            public UserContextBuilder picture(String picture) {
                context.picture = picture;
                return this;
            }

            public UserContextBuilder authProvider(String authProvider) {
                context.authProvider = authProvider;
                return this;
            }

            public UserContextBuilder authType(String authType) {
                context.authType = authType;
                return this;
            }

            public UserContextBuilder roles(java.util.List<String> roles) {
                context.roles = roles;
                return this;
            }

            public UserContextBuilder additionalAttributes(Map<String, Object> additionalAttributes) {
                context.additionalAttributes = additionalAttributes;
                return this;
            }

            public UserContext build() {
                return context;
            }
        }
    }
}