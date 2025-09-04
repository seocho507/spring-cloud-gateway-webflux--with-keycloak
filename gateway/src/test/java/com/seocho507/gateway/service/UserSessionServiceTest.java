package com.seocho507.gateway.service;

import com.seocho507.gateway.domain.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserSessionService Tests")
class UserSessionServiceTest {

    @Mock
    private ReactiveRedisTemplate<String, Object> redisTemplate;
    
    @Mock
    private ReactiveValueOperations<String, Object> valueOperations;

    private UserSessionService userSessionService;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        userSessionService = new UserSessionService(redisTemplate);
    }

    @Test
    @DisplayName("should create session for OAuth2User")
    void shouldCreateSessionForOAuth2User() {
        // Given
        OAuth2User oauth2User = createMockOAuth2User();
        when(valueOperations.set(anyString(), any(UserSession.class), any(Duration.class)))
            .thenReturn(Mono.just(true));

        // When & Then
        StepVerifier.create(userSessionService.createSession(oauth2User))
            .assertNext(session -> {
                assertThat(session.getSessionId()).isNotNull();
                assertThat(session.getUserId()).isEqualTo("test-user-id");
                assertThat(session.getEmail()).isEqualTo("test@example.com");
                assertThat(session.getName()).isEqualTo("Test User");
                assertThat(session.getAuthProvider()).isEqualTo("google");
                assertThat(session.getAuthType()).isEqualTo("OAuth2");
                assertThat(session.isActive()).isTrue();
            })
            .verifyComplete();

        verify(valueOperations).set(anyString(), any(UserSession.class), any(Duration.class));
    }

    @Test
    @DisplayName("should create session for OidcUser")
    void shouldCreateSessionForOidcUser() {
        // Given
        OidcUser oidcUser = createMockOidcUser();
        when(valueOperations.set(anyString(), any(UserSession.class), any(Duration.class)))
            .thenReturn(Mono.just(true));

        // When & Then
        StepVerifier.create(userSessionService.createSession(oidcUser))
            .assertNext(session -> {
                assertThat(session.getSessionId()).isNotNull();
                assertThat(session.getUserId()).isEqualTo("oidc-user-id");
                assertThat(session.getEmail()).isEqualTo("oidc@example.com");
                assertThat(session.getName()).isEqualTo("OIDC User");
                assertThat(session.getAuthProvider()).isEqualTo("keycloak");
                assertThat(session.getAuthType()).isEqualTo("OIDC");
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should retrieve session by id")
    void shouldRetrieveSessionById() {
        // Given
        String sessionId = "test-session-id";
        UserSession existingSession = createTestSession(sessionId);
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.just(existingSession));

        // When & Then
        StepVerifier.create(userSessionService.getSession(sessionId))
            .assertNext(session -> {
                assertThat(session.getSessionId()).isEqualTo(sessionId);
                assertThat(session.isActive()).isTrue();
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should return empty when session not found")
    void shouldReturnEmptyWhenSessionNotFound() {
        // Given
        String sessionId = "non-existent-session";
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.empty());

        // When & Then
        StepVerifier.create(userSessionService.getSession(sessionId))
            .verifyComplete();
    }

    @Test
    @DisplayName("should refresh session and update last accessed time")
    void shouldRefreshSessionAndUpdateLastAccessedTime() {
        // Given
        String sessionId = "test-session-id";
        UserSession existingSession = createTestSession(sessionId);
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.just(existingSession));
        when(valueOperations.set(anyString(), any(UserSession.class), any(Duration.class)))
            .thenReturn(Mono.just(true));

        // When & Then
        StepVerifier.create(userSessionService.refreshSession(sessionId))
            .assertNext(session -> {
                assertThat(session.getLastAccessedAt()).isAfter(existingSession.getLastAccessedAt());
                assertThat(session.getExpiresAt()).isAfter(existingSession.getExpiresAt());
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should invalidate session")
    void shouldInvalidateSession() {
        // Given
        String sessionId = "test-session-id";
        when(redisTemplate.delete("user:session:" + sessionId))
            .thenReturn(Mono.just(1L));

        // When & Then
        StepVerifier.create(userSessionService.invalidateSession(sessionId))
            .verifyComplete();

        verify(redisTemplate).delete("user:session:" + sessionId);
    }

    @Test
    @DisplayName("should get active session count")
    void shouldGetActiveSessionCount() {
        // Given
        when(redisTemplate.scan(any())).thenReturn(Flux.just("user:session:1", "user:session:2"));

        // When & Then
        StepVerifier.create(userSessionService.getActiveSessionCount())
            .expectNext(2L)
            .verifyComplete();
    }

    @Test
    @DisplayName("should filter expired sessions during cleanup")
    void shouldFilterExpiredSessionsDuringCleanup() {
        // Given
        UserSession activeSession = createTestSession("active-session");
        UserSession expiredSession = createExpiredSession("expired-session");
        
        when(redisTemplate.scan(any()))
            .thenReturn(Flux.just("user:session:active-session", "user:session:expired-session"));
        when(valueOperations.get("user:session:active-session"))
            .thenReturn(Mono.just(activeSession));
        when(valueOperations.get("user:session:expired-session"))
            .thenReturn(Mono.just(expiredSession));
        when(redisTemplate.delete("user:session:expired-session"))
            .thenReturn(Mono.just(1L));

        // When & Then
        StepVerifier.create(userSessionService.cleanupExpiredSessions())
            .expectNext(1L)
            .verifyComplete();

        verify(redisTemplate).delete("user:session:expired-session");
        verify(redisTemplate, never()).delete("user:session:active-session");
    }

    private OAuth2User createMockOAuth2User() {
        OAuth2User mockUser = mock(OAuth2User.class);
        lenient().when(mockUser.getName()).thenReturn("test@example.com");
        lenient().when(mockUser.getAttribute("email")).thenReturn("test@example.com");
        lenient().when(mockUser.getAttribute("name")).thenReturn("Test User");
        lenient().when(mockUser.getAttribute("picture")).thenReturn("http://example.com/picture.jpg");
        lenient().when(mockUser.getAttribute("sub")).thenReturn("test-user-id");
        lenient().when(mockUser.getAttributes()).thenReturn(Map.of(
            "email", "test@example.com",
            "name", "Test User",
            "picture", "http://example.com/picture.jpg",
            "sub", "test-user-id"
        ));
        return mockUser;
    }

    private OidcUser createMockOidcUser() {
        OidcUser mockUser = mock(OidcUser.class);
        lenient().when(mockUser.getSubject()).thenReturn("oidc-user-id");
        lenient().when(mockUser.getEmail()).thenReturn("oidc@example.com");
        lenient().when(mockUser.getFullName()).thenReturn("OIDC User");
        lenient().when(mockUser.getPicture()).thenReturn("http://example.com/oidc-picture.jpg");
        lenient().when(mockUser.getAttribute("preferred_username")).thenReturn("oidc-user");
        return mockUser;
    }

    private UserSession createTestSession(String sessionId) {
        return UserSession.builder()
            .sessionId(sessionId)
            .userId("test-user-id")
            .email("test@example.com")
            .name("Test User")
            .picture("http://example.com/picture.jpg")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(300))
            .lastAccessedAt(Instant.now().minusSeconds(60))
            .expiresAt(Instant.now().plusSeconds(3300))
            .additionalAttributes(Map.of())
            .build();
    }

    private UserSession createExpiredSession(String sessionId) {
        return UserSession.builder()
            .sessionId(sessionId)
            .userId("expired-user-id")
            .email("expired@example.com")
            .name("Expired User")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(4000))
            .lastAccessedAt(Instant.now().minusSeconds(3700))
            .expiresAt(Instant.now().minusSeconds(100)) // Expired 100 seconds ago
            .additionalAttributes(Map.of())
            .build();
    }
}