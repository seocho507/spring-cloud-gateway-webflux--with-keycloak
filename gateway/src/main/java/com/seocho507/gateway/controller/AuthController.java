package com.seocho507.gateway.controller;

import com.seocho507.gateway.service.JwtTokenService;
import com.seocho507.gateway.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class AuthController {

    private final JwtTokenService jwtTokenService;
    private final UserSessionService userSessionService;

    @GetMapping("/")
    public Mono<Map<String, Object>> index(Principal principal) {
        if (principal == null) {
            return Mono.just(Map.of(
                    "message", "Welcome to MSA Gateway",
                    "status", "anonymous",
                    "login_urls", Map.of(
                            "keycloak", "/oauth2/authorization/keycloak",
                            "google", "/oauth2/authorization/google"
                    )
            ));
        }

        Map<String, Object> response = new HashMap<>();
        response.put("message", "Welcome to MSA Gateway");
        response.put("status", "authenticated");
        response.put("username", principal.getName());

        return Mono.just(response);
    }

    @GetMapping("/user")
    public Mono<Map<String, Object>> user(@AuthenticationPrincipal OAuth2User oauth2User,
                                          @AuthenticationPrincipal OidcUser oidcUser,
                                          @AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> userInfo = new HashMap<>();

        if (oidcUser != null) {
            // OIDC User (Keycloak) - Create session
            userInfo.put("type", "OIDC");
            userInfo.put("sub", oidcUser.getSubject());
            userInfo.put("name", oidcUser.getFullName());
            userInfo.put("email", oidcUser.getEmail());
            userInfo.put("preferred_username", oidcUser.getAttribute("preferred_username"));
            userInfo.put("given_name", oidcUser.getGivenName());
            userInfo.put("family_name", oidcUser.getFamilyName());
            userInfo.put("id_token", oidcUser.getIdToken().getTokenValue());
            userInfo.put("claims", oidcUser.getClaims());

            // Create user session for OIDC user
            return userSessionService.createSession(oidcUser)
                    .map(session -> {
                        userInfo.put("session_id", session.getSessionId());
                        userInfo.put("session_expires_at", session.getExpiresAt());
                        return userInfo;
                    });
        } else if (oauth2User != null) {
            // OAuth2 User (Google direct) - Generate JWT token and create session
            userInfo.put("type", "OAuth2");
            userInfo.put("name", oauth2User.getAttribute("name"));
            userInfo.put("email", oauth2User.getAttribute("email"));
            userInfo.put("picture", oauth2User.getAttribute("picture"));

            // Generate JWT token for OAuth2 user
            String generatedToken = jwtTokenService.generateTokenForOAuth2User(oauth2User);
            userInfo.put("jwt_token", generatedToken);
            userInfo.put("token_type", "Bearer");
            userInfo.put("expires_in", 3600);

            // Create user session
            return userSessionService.createSession(oauth2User)
                    .map(session -> {
                        userInfo.put("session_id", session.getSessionId());
                        userInfo.put("session_expires_at", session.getExpiresAt());
                        userInfo.put("attributes", oauth2User.getAttributes());
                        return userInfo;
                    });
        } else if (jwt != null) {
            // JWT Token (Resource Server)
            userInfo.put("type", "JWT");
            userInfo.put("sub", jwt.getSubject());
            userInfo.put("preferred_username", jwt.getClaimAsString("preferred_username"));
            userInfo.put("email", jwt.getClaimAsString("email"));
            userInfo.put("name", jwt.getClaimAsString("name"));
            userInfo.put("token", jwt.getTokenValue());
            userInfo.put("claims", jwt.getClaims());
        } else {
            return Mono.just(Map.of("error", "Not authenticated"));
        }

        return Mono.just(userInfo);
    }

    @GetMapping("/login-info")
    public Mono<Map<String, Object>> loginInfo() {
        return Mono.just(Map.of(
                "login_options", Map.of(
                        "keycloak", Map.of(
                                "url", "/oauth2/authorization/keycloak",
                                "description", "Login with Keycloak (supports Google, GitHub, Kakao)"
                        ),
                        "google_direct", Map.of(
                                "url", "/oauth2/authorization/google",
                                "description", "Login directly with Google"
                        )
                ),
                "logout", "/logout",
                "user_info", "/user",
                "note", "Keycloak login provides social login integration"
        ));
    }

    @GetMapping("/token-info")
    public Mono<Map<String, Object>> tokenInfo(@AuthenticationPrincipal Jwt jwt,
                                               @AuthenticationPrincipal OAuth2User oauth2User,
                                               @AuthenticationPrincipal OidcUser oidcUser) {
        Map<String, Object> tokenInfo = new HashMap<>();

        if (jwt != null) {
            // Direct JWT token (Resource Server)
            tokenInfo.put("source", "JWT Resource Server");
            tokenInfo.put("issuer", jwt.getIssuer());
            tokenInfo.put("subject", jwt.getSubject());
            tokenInfo.put("audience", jwt.getAudience());
            tokenInfo.put("issued_at", jwt.getIssuedAt());
            tokenInfo.put("expires_at", jwt.getExpiresAt());
            tokenInfo.put("headers", jwt.getHeaders());
            tokenInfo.put("claims", jwt.getClaims());
            tokenInfo.put("token", jwt.getTokenValue());
        } else if (oidcUser != null) {
            // OIDC token from Keycloak
            tokenInfo.put("source", "OIDC (Keycloak)");
            tokenInfo.put("id_token", oidcUser.getIdToken().getTokenValue());
            tokenInfo.put("issuer", oidcUser.getIssuer());
            tokenInfo.put("subject", oidcUser.getSubject());
            tokenInfo.put("issued_at", oidcUser.getIssuedAt());
            tokenInfo.put("expires_at", oidcUser.getExpiresAt());
            tokenInfo.put("claims", oidcUser.getClaims());
        } else if (oauth2User != null) {
            // OAuth2 user - generate JWT token
            tokenInfo.put("source", "OAuth2 (Google) - Generated JWT");
            String generatedToken = jwtTokenService.generateTokenForOAuth2User(oauth2User);
            tokenInfo.put("generated_jwt", generatedToken);
            tokenInfo.put("token_type", "Bearer");
            tokenInfo.put("expires_in", 3600);

            // Parse the generated token to show its contents
            Map<String, Object> parsedToken = jwtTokenService.validateAndParseToken(generatedToken);
            tokenInfo.put("parsed_claims", parsedToken);
            tokenInfo.put("user_attributes", oauth2User.getAttributes());
        } else {
            return Mono.just(Map.of("error", "No authentication token found"));
        }

        return Mono.just(tokenInfo);
    }

    /**
     * Parse and validate any JWT token
     * Query parameter: /parse-token?token=your_jwt_token
     */
    @GetMapping("/parse-token")
    public Mono<Map<String, Object>> parseToken(@RequestParam String token) {
        Map<String, Object> result = new HashMap<>();

        try {
            Map<String, Object> claims = jwtTokenService.validateAndParseToken(token);
            result.put("status", "valid");
            result.put("claims", claims);
            result.put("parsed_at", System.currentTimeMillis());

            // Extract common fields for easier access
            result.put("subject", claims.get("sub"));
            result.put("issuer", claims.get("iss"));
            result.put("expiration", claims.get("exp"));
            result.put("issued_at", claims.get("iat"));
            result.put("email", claims.get("email"));
            result.put("name", claims.get("name"));

        } catch (Exception e) {
            result.put("status", "invalid");
            result.put("error", e.getMessage());
            result.put("error_type", e.getClass().getSimpleName());
        }

        return Mono.just(result);
    }

    /**
     * Session Management Endpoints
     */
    @GetMapping("/session/{sessionId}")
    public Mono<Map<String, Object>> getSession(@PathVariable String sessionId) {
        return userSessionService.getSession(sessionId)
                .map(session -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("status", "valid");

                    Map<String, Object> sessionMap = new HashMap<>();
                    sessionMap.put("sessionId", session.getSessionId());
                    sessionMap.put("userId", session.getUserId());
                    sessionMap.put("email", session.getEmail());
                    sessionMap.put("name", session.getName());
                    sessionMap.put("picture", session.getPicture());
                    sessionMap.put("authProvider", session.getAuthProvider());
                    sessionMap.put("authType", session.getAuthType());
                    sessionMap.put("roles", session.getRoles());
                    sessionMap.put("createdAt", session.getCreatedAt());
                    sessionMap.put("lastAccessedAt", session.getLastAccessedAt());
                    sessionMap.put("expiresAt", session.getExpiresAt());
                    sessionMap.put("active", session.isActive());
                    response.put("session", sessionMap);
                    return response;
                })
                .switchIfEmpty(Mono.just(Map.of(
                        "status", "invalid",
                        "message", "Session not found or expired"
                )));
    }

    @PostMapping("/session/{sessionId}/refresh")
    public Mono<Map<String, Object>> refreshSession(@PathVariable String sessionId) {
        return userSessionService.refreshSession(sessionId)
                .map(session -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("status", "refreshed");
                    response.put("sessionId", session.getSessionId());
                    response.put("expiresAt", session.getExpiresAt());
                    response.put("lastAccessedAt", session.getLastAccessedAt());
                    return response;
                })
                .switchIfEmpty(Mono.just(Map.of(
                        "status", "error",
                        "message", "Session not found or cannot be refreshed"
                )));
    }

    @DeleteMapping("/session/{sessionId}")
    public Mono<Map<String, Object>> invalidateSession(@PathVariable String sessionId) {
        return userSessionService.invalidateSession(sessionId)
                .then(Mono.just(Map.of(
                        "status", "invalidated",
                        "sessionId", sessionId,
                        "message", "Session successfully invalidated"
                )));
    }

    @DeleteMapping("/sessions/user/{userId}")
    public Mono<Map<String, Object>> invalidateAllUserSessions(@PathVariable String userId) {
        return userSessionService.invalidateAllUserSessions(userId)
                .then(Mono.just(Map.of(
                        "status", "invalidated",
                        "userId", userId,
                        "message", "All user sessions invalidated"
                )));
    }

    @GetMapping("/sessions/user/{userId}")
    public Mono<Map<String, Object>> getUserActiveSessions(@PathVariable String userId) {
        return userSessionService.getActiveUserSessions(userId)
                .collectList()
                .map(sessions -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("status", "success");
                    response.put("userId", userId);
                    response.put("activeSessionCount", sessions.size());
                    response.put("sessions", sessions.stream()
                            .map(session -> {
                                Map<String, Object> sessionMap = new HashMap<>();
                                sessionMap.put("sessionId", session.getSessionId());
                                sessionMap.put("createdAt", session.getCreatedAt());
                                sessionMap.put("lastAccessedAt", session.getLastAccessedAt());
                                sessionMap.put("expiresAt", session.getExpiresAt());
                                sessionMap.put("authProvider", session.getAuthProvider());
                                return sessionMap;
                            })
                            .toList());
                    return response;
                });
    }

    @GetMapping("/sessions/stats")
    public Mono<Map<String, Object>> getSessionStats() {
        return userSessionService.getActiveSessionCount()
                .map(count -> {
                    Map<String, Object> stats = new HashMap<>();
                    stats.put("activeSessionCount", count);
                    stats.put("timestamp", System.currentTimeMillis());
                    return stats;
                });
    }

    @PostMapping("/sessions/cleanup")
    public Mono<Map<String, Object>> cleanupExpiredSessions() {
        return userSessionService.cleanupExpiredSessions()
                .map(cleanedCount -> Map.of(
                        "status", "completed",
                        "cleanedSessionCount", cleanedCount,
                        "timestamp", System.currentTimeMillis()
                ));
    }

    /**
     * Utility endpoint to validate session from other microservices
     */
    @PostMapping("/session/validate")
    public Mono<Map<String, Object>> validateSession(@RequestBody Map<String, String> request) {
        String sessionId = request.get("sessionId");
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.just(Map.of(
                    "valid", false,
                    "error", "Session ID is required"
            ));
        }

        return userSessionService.getSession(sessionId)
                .map(session -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("valid", true);
                    response.put("userId", session.getUserId());
                    response.put("email", session.getEmail());
                    response.put("name", session.getName());
                    response.put("authProvider", session.getAuthProvider());
                    response.put("roles", session.getRoles());
                    response.put("expiresAt", session.getExpiresAt());
                    return response;
                })
                .switchIfEmpty(Mono.just(Map.of(
                        "valid", false,
                        "error", "Invalid or expired session"
                )));
    }
}