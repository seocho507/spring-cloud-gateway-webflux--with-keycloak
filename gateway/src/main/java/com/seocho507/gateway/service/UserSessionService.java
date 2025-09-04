package com.seocho507.gateway.service;

import com.seocho507.gateway.domain.UserSession;
import com.seocho507.gateway.util.ReactiveLoggingUtil;
import com.seocho507.gateway.util.ReactiveLoggingUtil.OperationType;
import com.seocho507.gateway.util.RequestContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserSessionService {

    private final ReactiveRedisTemplate<String, Object> redisTemplate;
    private final ReactiveLoggingUtil loggingUtil;

    @Value("${app.session.timeout:3600}")
    private long sessionTimeoutSeconds;

    @Value("${app.session.cleanup-interval:300}")
    private long cleanupIntervalSeconds;

    private static final String SESSION_KEY_PREFIX = "user:session:";
    private static final String USER_SESSIONS_KEY_PREFIX = "user:sessions:";

    public Mono<UserSession> createSession(OAuth2User oauth2User) {
        String sessionId = generateSessionId();
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(sessionTimeoutSeconds);

        UserSession session = UserSession.builder()
                .sessionId(sessionId)
                .userId(oauth2User.getName())
                .email(extractAttribute(oauth2User, "email"))
                .name(extractAttribute(oauth2User, "name"))
                .picture(extractAttribute(oauth2User, "picture"))
                .authProvider(determineAuthProvider(oauth2User))
                .authType(oauth2User instanceof OidcUser ? "oidc" : "oauth2")
                .roles(extractRoles(oauth2User))
                .additionalAttributes(extractAdditionalAttributes(oauth2User))
                .createdAt(now)
                .lastAccessedAt(now)
                .expiresAt(expiresAt)
                .active(true)
                .build();

        return loggingUtil.withLogging(
                saveSession(session),
                String.format("Create session for user: %s", session.getUserId()),
                OperationType.CRITICAL
        );
    }

    public Mono<UserSession> getSession(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.empty();
        }

        return loggingUtil.withLogging(
                redisTemplate.opsForValue()
                        .get(SESSION_KEY_PREFIX + sessionId)
                        .cast(UserSession.class)
                        .flatMap(session -> {
                            if (session.isExpired()) {
                                return invalidateSession(sessionId).then(Mono.empty());
                            }

                            session.updateLastAccessed();
                            return saveSession(session);
                        })
                        .onErrorResume(error -> Mono.empty()),
                "Get session: " + sessionId,
                OperationType.QUERY
        );
    }

    public Mono<UserSession> refreshSession(String sessionId) {
        Mono<UserSession> refreshMono = getSession(sessionId)
                .flatMap(session -> {
                    Instant newExpiresAt = Instant.now().plusSeconds(sessionTimeoutSeconds);
                    session.setExpiresAt(newExpiresAt);
                    session.updateLastAccessed();

                    return saveSession(session);
                });
        
        return loggingUtil.withLogging(
                refreshMono,
                "Refresh session: " + sessionId,
                OperationType.BUSINESS
        );
    }

    public Mono<Void> invalidateSession(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.empty();
        }

        Mono<Void> invalidateMono = redisTemplate.opsForValue()
                .get(SESSION_KEY_PREFIX + sessionId)
                .cast(UserSession.class)
                .flatMap(session -> {
                    return redisTemplate.delete(SESSION_KEY_PREFIX + sessionId)
                            .then(removeFromUserSessions(session.getUserId(), sessionId))
                            .then();
                })
                .then();
        
        return loggingUtil.withLogging(
                invalidateMono,
                "Invalidate session: " + sessionId,
                OperationType.CRITICAL
        ).then();
    }

    public Mono<Void> invalidateAllUserSessions(String userId) {
        Mono<Void> invalidateAllMono = getUserSessions(userId)
                .flatMap(sessionIds -> Flux.fromIterable(sessionIds)
                        .flatMap(this::invalidateSession)
                        .then());
        
        return loggingUtil.withLogging(
                invalidateAllMono,
                "Invalidate all sessions for user: " + userId,
                OperationType.CRITICAL
        ).then();
    }

    public Mono<Boolean> isSessionValid(String sessionId) {
        return getSession(sessionId)
                .map(session -> session.isActive() && !session.isExpired())
                .defaultIfEmpty(false);
    }

    public Flux<UserSession> getActiveUserSessions(String userId) {
        return getUserSessions(userId)
                .flatMapMany(Flux::fromIterable)
                .flatMap(this::getSession)
                .filter(session -> session.isActive() && !session.isExpired());
    }

    public Mono<Long> getActiveSessionCount() {
        return redisTemplate.keys(SESSION_KEY_PREFIX + "*")
                .count();
    }

    private Mono<UserSession> saveSession(UserSession session) {
        Duration ttl = Duration.ofSeconds(session.getTimeToLiveSeconds());

        return redisTemplate.opsForValue()
                .set(SESSION_KEY_PREFIX + session.getSessionId(), session, ttl)
                .then(addToUserSessions(session.getUserId(), session.getSessionId()))
                .thenReturn(session);
    }

    private Mono<Set<String>> getUserSessions(String userId) {
        return redisTemplate.opsForSet()
                .members(USER_SESSIONS_KEY_PREFIX + userId)
                .cast(String.class)
                .collect(HashSet::new, Set::add);
    }

    private Mono<Long> addToUserSessions(String userId, String sessionId) {
        return redisTemplate.opsForSet()
                .add(USER_SESSIONS_KEY_PREFIX + userId, sessionId);
    }

    private Mono<Long> removeFromUserSessions(String userId, String sessionId) {
        return redisTemplate.opsForSet()
                .remove(USER_SESSIONS_KEY_PREFIX + userId, sessionId);
    }

    private String generateSessionId() {
        return UUID.randomUUID().toString().replace("-", "") +
                System.currentTimeMillis() +
                ThreadLocalRandom.current().nextInt(1000, 9999);
    }

    private String extractAttribute(OAuth2User oauth2User, String attributeName) {
        Object attribute = oauth2User.getAttribute(attributeName);
        return attribute != null ? attribute.toString() : null;
    }

    private String determineAuthProvider(OAuth2User oauth2User) {
        if (oauth2User instanceof OidcUser) {
            String issuer = ((OidcUser) oauth2User).getIdToken().getIssuer().toString();
            if (issuer.contains("accounts.google.com")) {
                return "google";
            } else if (issuer.contains("keycloak")) {
                return "keycloak";
            }
            return "oidc";
        }
        return "oauth2";
    }

    private List<String> extractRoles(OAuth2User oauth2User) {
        Object authorities = oauth2User.getAttribute("authorities");
        if (authorities instanceof Collection) {
            return ((Collection<?>) authorities).stream()
                    .map(Object::toString)
                    .toList();
        }

        Object roles = oauth2User.getAttribute("roles");
        if (roles instanceof Collection) {
            return ((Collection<?>) roles).stream()
                    .map(Object::toString)
                    .toList();
        }

        return List.of("USER");
    }

    private Map<String, Object> extractAdditionalAttributes(OAuth2User oauth2User) {
        Map<String, Object> additionalAttrs = new HashMap<>();

        oauth2User.getAttributes().forEach((key, value) -> {
            if (!Set.of("email", "name", "picture", "sub").contains(key)) {
                additionalAttrs.put(key, value);
            }
        });

        return additionalAttrs;
    }

    // 정기적인 만료된 세션 정리 (스케줄러나 별도 태스크로 실행)
    public Mono<Long> cleanupExpiredSessions() {
        Mono<Long> cleanupMono = redisTemplate.keys(SESSION_KEY_PREFIX + "*")
                .flatMap(key -> redisTemplate.opsForValue().get(key)
                        .cast(UserSession.class)
                        .filter(UserSession::isExpired)
                        .flatMap(session -> invalidateSession(session.getSessionId()).thenReturn(1L))
                        .defaultIfEmpty(0L))
                .reduce(Long::sum);
        
        return loggingUtil.withConditionalLogging(
                cleanupMono,
                "Cleanup expired sessions",
                count -> count > 0
        );
    }

    public Flux<UserSession> getActiveSessions() {
        return loggingUtil.withLogging(
                redisTemplate.keys(SESSION_KEY_PREFIX + "*")
                        .flatMap(key -> redisTemplate.opsForValue().get(key))
                        .cast(UserSession.class)
                        .filter(session -> session.isActive() && !session.isExpired()),
                "Get active sessions",
                OperationType.QUERY,
                100  // Log every 100 items
        );
    }

    public Mono<Boolean> deleteSession(String sessionId) {
        if (sessionId == null || sessionId.trim().isEmpty()) {
            return Mono.just(false);
        }

        Mono<Boolean> deleteMono = redisTemplate.hasKey(SESSION_KEY_PREFIX + sessionId)
                .flatMap(exists -> {
                    if (!exists) {
                        return Mono.just(false);
                    }
                    return invalidateSession(sessionId).thenReturn(true);
                });
        
        return loggingUtil.withConditionalLogging(
                deleteMono,
                "Delete session: " + sessionId,
                deleted -> deleted
        );
    }
}