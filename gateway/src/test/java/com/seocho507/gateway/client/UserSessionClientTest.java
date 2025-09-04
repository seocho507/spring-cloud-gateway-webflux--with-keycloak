package com.seocho507.gateway.client;

import com.seocho507.gateway.domain.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserSessionClient Tests")
class UserSessionClientTest {

    @Mock
    private ReactiveRedisTemplate<String, Object> redisTemplate;
    
    @Mock
    private ReactiveValueOperations<String, Object> valueOperations;
    
    @Mock
    private WebClient webClient;
    
    @Mock
    private WebClient.RequestBodyUriSpec requestBodyUriSpec;
    
    @Mock
    private WebClient.RequestBodySpec requestBodySpec;
    
    @Mock
    private WebClient.ResponseSpec responseSpec;

    private UserSessionClient userSessionClient;

    @BeforeEach
    void setUp() {
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        userSessionClient = new UserSessionClient(redisTemplate, webClient);
    }

    @Test
    @DisplayName("should retrieve session from Redis")
    void shouldRetrieveSessionFromRedis() {
        // Given
        String sessionId = "test-session-id";
        UserSession session = createTestSession(sessionId);
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.just(session));

        // When & Then
        StepVerifier.create(userSessionClient.getSessionFromRedis(sessionId))
            .assertNext(retrievedSession -> {
                assertThat(retrievedSession.getSessionId()).isEqualTo(sessionId);
                assertThat(retrievedSession.isActive()).isTrue();
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should return empty for expired session")
    void shouldReturnEmptyForExpiredSession() {
        // Given
        String sessionId = "expired-session-id";
        UserSession expiredSession = createExpiredSession(sessionId);
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.just(expiredSession));

        // When & Then
        StepVerifier.create(userSessionClient.getSessionFromRedis(sessionId))
            .verifyComplete();
    }

    @Test
    @DisplayName("should validate session via HTTP")
    void shouldValidateSessionViaHttp() {
        // Given
        String sessionId = "test-session-id";
        Map<String, Object> response = Map.of(
            "valid", true,
            "userId", "test-user-id",
            "email", "test@example.com",
            "name", "Test User",
            "authProvider", "google",
            "roles", List.of("USER")
        );

        when(webClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.bodyValue(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(response));

        // When & Then
        StepVerifier.create(userSessionClient.validateSessionViaHttp(sessionId))
            .assertNext(result -> {
                assertThat(result.isValid()).isTrue();
                assertThat(result.getUserId()).isEqualTo("test-user-id");
                assertThat(result.getEmail()).isEqualTo("test@example.com");
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should extract session ID from X-Session-ID header")
    void shouldExtractSessionIdFromHeader() {
        // Given
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        org.springframework.http.HttpHeaders headers = mock(org.springframework.http.HttpHeaders.class);
        
        when(request.getHeaders()).thenReturn(headers);
        when(headers.getFirst("X-Session-ID")).thenReturn("header-session-id");

        // When
        String sessionId = userSessionClient.extractSessionId(request);

        // Then
        assertThat(sessionId).isEqualTo("header-session-id");
    }

    @Test
    @DisplayName("should extract session ID from Authorization header")
    void shouldExtractSessionIdFromAuthorizationHeader() {
        // Given
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        org.springframework.http.HttpHeaders headers = mock(org.springframework.http.HttpHeaders.class);
        
        when(request.getHeaders()).thenReturn(headers);
        when(headers.getFirst("X-Session-ID")).thenReturn(null);
        when(headers.getFirst("Authorization")).thenReturn("Session auth-session-id");

        // When
        String sessionId = userSessionClient.extractSessionId(request);

        // Then
        assertThat(sessionId).isEqualTo("auth-session-id");
    }

    @Test
    @DisplayName("should extract session ID from cookie")
    void shouldExtractSessionIdFromCookie() {
        // Given
        ServerHttpRequest request = mock(ServerHttpRequest.class);
        org.springframework.http.HttpHeaders headers = mock(org.springframework.http.HttpHeaders.class);
        
        when(request.getHeaders()).thenReturn(headers);
        when(headers.getFirst("X-Session-ID")).thenReturn(null);
        when(headers.getFirst("Authorization")).thenReturn(null);
        when(headers.getFirst("Cookie")).thenReturn("SESSION_ID=cookie-session-id; other=value");

        // When
        String sessionId = userSessionClient.extractSessionId(request);

        // Then
        assertThat(sessionId).isEqualTo("cookie-session-id");
    }

    @Test
    @DisplayName("should get current user context from Redis session")
    void shouldGetCurrentUserContextFromRedisSession() {
        // Given
        String sessionId = "test-session-id";
        UserSession session = createTestSession(sessionId);
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.just(session));

        // When & Then
        StepVerifier.create(userSessionClient.getCurrentUserContext(sessionId))
            .assertNext(context -> {
                assertThat(context.getSessionId()).isEqualTo(sessionId);
                assertThat(context.getUserId()).isEqualTo("test-user-id");
                assertThat(context.getEmail()).isEqualTo("test@example.com");
                assertThat(context.getName()).isEqualTo("Test User");
                assertThat(context.getAuthProvider()).isEqualTo("google");
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should fallback to HTTP validation when Redis fails")
    void shouldFallbackToHttpValidationWhenRedisFails() {
        // Given
        String sessionId = "test-session-id";
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.empty());

        Map<String, Object> httpResponse = Map.of(
            "valid", true,
            "userId", "http-user-id",
            "email", "http@example.com",
            "name", "HTTP User",
            "authProvider", "keycloak",
            "roles", List.of("USER", "ADMIN")
        );

        when(webClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.bodyValue(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(httpResponse));

        // When & Then
        StepVerifier.create(userSessionClient.getCurrentUserContext(sessionId))
            .assertNext(context -> {
                assertThat(context.getSessionId()).isEqualTo(sessionId);
                assertThat(context.getUserId()).isEqualTo("http-user-id");
                assertThat(context.getEmail()).isEqualTo("http@example.com");
                assertThat(context.getName()).isEqualTo("HTTP User");
                assertThat(context.getAuthProvider()).isEqualTo("keycloak");
                assertThat(context.getRoles()).containsExactly("USER", "ADMIN");
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("should return empty when both Redis and HTTP validation fail")
    void shouldReturnEmptyWhenBothRedisAndHttpValidationFail() {
        // Given
        String sessionId = "invalid-session-id";
        when(valueOperations.get("user:session:" + sessionId))
            .thenReturn(Mono.empty());

        Map<String, Object> httpResponse = Map.of(
            "valid", false,
            "error", "Session not found"
        );

        when(webClient.post()).thenReturn(requestBodyUriSpec);
        when(requestBodyUriSpec.uri(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.bodyValue(any())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.bodyToMono(Map.class)).thenReturn(Mono.just(httpResponse));

        // When & Then
        StepVerifier.create(userSessionClient.getCurrentUserContext(sessionId))
            .verifyComplete();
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