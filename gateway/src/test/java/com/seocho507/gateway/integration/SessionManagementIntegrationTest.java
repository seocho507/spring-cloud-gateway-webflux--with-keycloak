package com.seocho507.gateway.integration;

import com.seocho507.gateway.domain.UserSession;
import com.seocho507.gateway.service.UserSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@Testcontainers
@ActiveProfiles("test")
@DisplayName("Session Management Integration Tests")
class SessionManagementIntegrationTest {

    @Container
    @ServiceConnection
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379)
            .withReuse(true);

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private UserSessionService userSessionService;

    private UserSession testSession;

    @BeforeEach
    void setUp() {
        // Create a test session for integration tests
        testSession = UserSession.builder()
            .sessionId("integration-test-session")
            .userId("test-user-id")
            .email("test@example.com")
            .name("Integration Test User")
            .picture("http://example.com/picture.jpg")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(300))
            .lastAccessedAt(Instant.now().minusSeconds(60))
            .expiresAt(Instant.now().plusSeconds(3300))
            .additionalAttributes(Map.of("test", "value"))
            .build();
    }

    @Test
    @DisplayName("should validate session via REST endpoint")
    void shouldValidateSessionViaRestEndpoint() {
        // Given - Create session first
        StepVerifier.create(userSessionService.createSession(testSession))
            .expectNextCount(1)
            .verifyComplete();

        Map<String, String> request = Map.of("sessionId", testSession.getSessionId());

        // When & Then
        webTestClient.post()
            .uri("/session/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.valid").isEqualTo(true)
            .jsonPath("$.userId").isEqualTo("test-user-id")
            .jsonPath("$.email").isEqualTo("test@example.com")
            .jsonPath("$.name").isEqualTo("Integration Test User")
            .jsonPath("$.authProvider").isEqualTo("google");
    }

    @Test
    @DisplayName("should return invalid for non-existent session")
    void shouldReturnInvalidForNonExistentSession() {
        // Given
        Map<String, String> request = Map.of("sessionId", "non-existent-session");

        // When & Then
        webTestClient.post()
            .uri("/session/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.valid").isEqualTo(false)
            .jsonPath("$.error").exists();
    }

    @Test
    @DisplayName("should retrieve session information via REST endpoint")
    void shouldRetrieveSessionInformationViaRestEndpoint() {
        // Given - Create session first
        StepVerifier.create(userSessionService.createSession(testSession))
            .expectNextCount(1)
            .verifyComplete();

        // When & Then
        webTestClient.get()
            .uri("/session/{sessionId}", testSession.getSessionId())
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("valid")
            .jsonPath("$.session.sessionId").isEqualTo(testSession.getSessionId())
            .jsonPath("$.session.userId").isEqualTo("test-user-id")
            .jsonPath("$.session.email").isEqualTo("test@example.com")
            .jsonPath("$.session.active").isEqualTo(true);
    }

    @Test
    @DisplayName("should refresh session via REST endpoint")
    void shouldRefreshSessionViaRestEndpoint() {
        // Given - Create session first
        StepVerifier.create(userSessionService.createSession(testSession))
            .expectNextCount(1)
            .verifyComplete();

        // When & Then
        webTestClient.post()
            .uri("/session/{sessionId}/refresh", testSession.getSessionId())
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("refreshed")
            .jsonPath("$.sessionId").isEqualTo(testSession.getSessionId())
            .jsonPath("$.expiresAt").exists()
            .jsonPath("$.lastAccessedAt").exists();
    }

    @Test
    @DisplayName("should invalidate session via REST endpoint")
    void shouldInvalidateSessionViaRestEndpoint() {
        // Given - Create session first
        StepVerifier.create(userSessionService.createSession(testSession))
            .expectNextCount(1)
            .verifyComplete();

        // When - Invalidate session
        webTestClient.delete()
            .uri("/session/{sessionId}", testSession.getSessionId())
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("invalidated")
            .jsonPath("$.sessionId").isEqualTo(testSession.getSessionId());

        // Then - Verify session is no longer retrievable
        webTestClient.get()
            .uri("/session/{sessionId}", testSession.getSessionId())
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("invalid");
    }

    @Test
    @DisplayName("should get session statistics")
    void shouldGetSessionStatistics() {
        // Given - Create multiple sessions
        StepVerifier.create(userSessionService.createSession(testSession))
            .expectNextCount(1)
            .verifyComplete();

        UserSession anotherSession = UserSession.builder()
            .sessionId("another-test-session")
            .userId("another-user-id")
            .email("another@example.com")
            .name("Another User")
            .authProvider("keycloak")
            .authType("OIDC")
            .roles(List.of("USER", "ADMIN"))
            .createdAt(Instant.now())
            .lastAccessedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .additionalAttributes(Map.of())
            .build();

        StepVerifier.create(userSessionService.createSession(anotherSession))
            .expectNextCount(1)
            .verifyComplete();

        // When & Then
        webTestClient.get()
            .uri("/sessions/stats")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.activeSessionCount").value(count -> {
                assertThat((Integer) count).isGreaterThanOrEqualTo(2);
            })
            .jsonPath("$.timestamp").exists();
    }

    @Test
    @DisplayName("should cleanup expired sessions")
    void shouldCleanupExpiredSessions() {
        // Given - Create expired session
        UserSession expiredSession = UserSession.builder()
            .sessionId("expired-session")
            .userId("expired-user-id")
            .email("expired@example.com")
            .name("Expired User")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(4000))
            .lastAccessedAt(Instant.now().minusSeconds(3700))
            .expiresAt(Instant.now().minusSeconds(100)) // Expired
            .additionalAttributes(Map.of())
            .build();

        // Manually save expired session to Redis for testing
        StepVerifier.create(userSessionService.createSession(expiredSession))
            .expectNextCount(1)
            .verifyComplete();

        // When & Then
        webTestClient.post()
            .uri("/sessions/cleanup")
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("completed")
            .jsonPath("$.cleanedSessionCount").exists()
            .jsonPath("$.timestamp").exists();
    }

    @Test
    @DisplayName("should handle session validation with missing session ID")
    void shouldHandleSessionValidationWithMissingSessionId() {
        // Given
        Map<String, String> request = Map.of();

        // When & Then
        webTestClient.post()
            .uri("/session/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.valid").isEqualTo(false)
            .jsonPath("$.error").isEqualTo("Session ID is required");
    }

    @Test
    @DisplayName("should handle session validation with empty session ID")
    void shouldHandleSessionValidationWithEmptySessionId() {
        // Given
        Map<String, String> request = Map.of("sessionId", "");

        // When & Then
        webTestClient.post()
            .uri("/session/validate")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(request)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.valid").isEqualTo(false)
            .jsonPath("$.error").isEqualTo("Session ID is required");
    }

    @Test
    @DisplayName("should get active sessions for user")
    void shouldGetActiveSessionsForUser() {
        // Given - Create sessions for the same user
        String userId = "multi-session-user";
        
        UserSession session1 = UserSession.builder()
            .sessionId("session-1")
            .userId(userId)
            .email("user@example.com")
            .name("Multi Session User")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(300))
            .lastAccessedAt(Instant.now().minusSeconds(60))
            .expiresAt(Instant.now().plusSeconds(3300))
            .additionalAttributes(Map.of())
            .build();

        UserSession session2 = UserSession.builder()
            .sessionId("session-2")
            .userId(userId)
            .email("user@example.com")
            .name("Multi Session User")
            .authProvider("keycloak")
            .authType("OIDC")
            .roles(List.of("USER"))
            .createdAt(Instant.now().minusSeconds(200))
            .lastAccessedAt(Instant.now().minusSeconds(30))
            .expiresAt(Instant.now().plusSeconds(3400))
            .additionalAttributes(Map.of())
            .build();

        StepVerifier.create(userSessionService.createSession(session1))
            .expectNextCount(1)
            .verifyComplete();
        
        StepVerifier.create(userSessionService.createSession(session2))
            .expectNextCount(1)
            .verifyComplete();

        // When & Then
        webTestClient.get()
            .uri("/sessions/user/{userId}", userId)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("success")
            .jsonPath("$.userId").isEqualTo(userId)
            .jsonPath("$.activeSessionCount").value(count -> {
                assertThat((Integer) count).isGreaterThanOrEqualTo(2);
            })
            .jsonPath("$.sessions").isArray();
    }

    @Test
    @DisplayName("should invalidate all user sessions")
    void shouldInvalidateAllUserSessions() {
        // Given - Create multiple sessions for the same user
        String userId = "multi-session-user-2";
        
        UserSession session1 = UserSession.builder()
            .sessionId("user2-session-1")
            .userId(userId)
            .email("user2@example.com")
            .name("Multi Session User 2")
            .authProvider("google")
            .authType("OAuth2")
            .roles(List.of("USER"))
            .createdAt(Instant.now())
            .lastAccessedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .additionalAttributes(Map.of())
            .build();

        UserSession session2 = UserSession.builder()
            .sessionId("user2-session-2")
            .userId(userId)
            .email("user2@example.com")
            .name("Multi Session User 2")
            .authProvider("keycloak")
            .authType("OIDC")
            .roles(List.of("USER"))
            .createdAt(Instant.now())
            .lastAccessedAt(Instant.now())
            .expiresAt(Instant.now().plusSeconds(3600))
            .additionalAttributes(Map.of())
            .build();

        StepVerifier.create(userSessionService.createSession(session1))
            .expectNextCount(1)
            .verifyComplete();
        
        StepVerifier.create(userSessionService.createSession(session2))
            .expectNextCount(1)
            .verifyComplete();

        // When
        webTestClient.delete()
            .uri("/sessions/user/{userId}", userId)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.status").isEqualTo("invalidated")
            .jsonPath("$.userId").isEqualTo(userId);

        // Then - Verify no active sessions remain for the user
        webTestClient.get()
            .uri("/sessions/user/{userId}", userId)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$.activeSessionCount").isEqualTo(0)
            .jsonPath("$.sessions").isEmpty();
    }
}