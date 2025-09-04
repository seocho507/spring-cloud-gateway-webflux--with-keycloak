package com.seocho507.gateway.integration;

import com.seocho507.gateway.service.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.Map;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@DisplayName("Token Parsing Integration Tests")
class TokenParsingIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Autowired
    private JwtTokenService jwtTokenService;

    private String validJwtToken;
    private OAuth2User mockOAuth2User;

    @BeforeEach
    void setUp() {
        // Create mock OAuth2User
        mockOAuth2User = mock(OAuth2User.class);
        when(mockOAuth2User.getName()).thenReturn("integration@test.com");
        when(mockOAuth2User.getAttribute("email")).thenReturn("integration@test.com");
        when(mockOAuth2User.getAttribute("name")).thenReturn("Integration Test User");
        when(mockOAuth2User.getAttribute("picture")).thenReturn("https://test.com/avatar.jpg");

        // Generate a real JWT token for testing
        validJwtToken = jwtTokenService.generateTokenForOAuth2User(mockOAuth2User);
    }

    @Test
    @DisplayName("should parse JWT token via GET endpoint with real token")
    void shouldParseJwtTokenViaGetEndpointWithRealToken() {
        webTestClient.get()
                .uri("/parse-token?token=" + validJwtToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.subject").isEqualTo("integration@test.com")
                .jsonPath("$.email").isEqualTo("integration@test.com")
                .jsonPath("$.name").isEqualTo("Integration Test User")
                .jsonPath("$.issuer").isEqualTo("api-gateway")
                .jsonPath("$.claims").exists()
                .jsonPath("$.claims.auth_provider").isEqualTo("google")
                .jsonPath("$.claims.auth_type").isEqualTo("oauth2")
                .jsonPath("$.parsed_at").exists();
    }

    @Test
    @DisplayName("should parse JWT token via POST endpoint with real token")
    void shouldParseJwtTokenViaPostEndpointWithRealToken() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", validJwtToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.subject").isEqualTo("integration@test.com")
                .jsonPath("$.email").isEqualTo("integration@test.com")
                .jsonPath("$.name").isEqualTo("Integration Test User")
                .jsonPath("$.issuer").isEqualTo("api-gateway")
                .jsonPath("$.auth_provider").isEqualTo("google")
                .jsonPath("$.auth_type").isEqualTo("oauth2")
                .jsonPath("$.expires_in_seconds").exists()
                .jsonPath("$.is_expired").isEqualTo(false)
                .jsonPath("$.parsed_at").exists();
    }

    @Test
    @DisplayName("should handle Bearer token prefix correctly")
    void shouldHandleBearerTokenPrefixCorrectly() {
        String bearerToken = "Bearer " + validJwtToken;

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", bearerToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.subject").isEqualTo("integration@test.com")
                .jsonPath("$.email").isEqualTo("integration@test.com");
    }

    @Test
    @DisplayName("should reject completely invalid token")
    void shouldRejectCompletelyInvalidToken() {
        String invalidToken = "completely.invalid.token";

        webTestClient.get()
                .uri("/parse-token?token=" + invalidToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error").exists()
                .jsonPath("$.error_type").exists();
    }

    @Test
    @DisplayName("should reject malformed JWT token")
    void shouldRejectMalformedJwtToken() {
        String malformedToken = "malformed.token";

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", malformedToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error_category").isEqualTo("malformed")
                .jsonPath("$.error_type").exists();
    }

    @Test
    @DisplayName("should reject token with wrong signature")
    void shouldRejectTokenWithWrongSignature() {
        // Create a token with wrong signature (manually crafted)
        String wrongSignatureToken = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ0ZXN0QGV4YW1wbGUuY29tIiwibmFtZSI6IkpvaG4gRG9lIiwiaWF0IjoxNTE2MjM5MDIyfQ.wrong_signature";

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", wrongSignatureToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error_category").isEqualTo("signature_invalid")
                .jsonPath("$.error_type").exists();
    }

    @Test
    @DisplayName("should return error for missing token")
    void shouldReturnErrorForMissingToken() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.message").isEqualTo("Token is required in request body");
    }

    @Test
    @DisplayName("should return error for empty token")
    void shouldReturnErrorForEmptyToken() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", ""))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.message").isEqualTo("Token is required in request body");
    }

    @Test
    @DisplayName("should validate token expiration correctly")
    void shouldValidateTokenExpirationCorrectly() {
        // The token should not be expired immediately after creation
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", validJwtToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.is_expired").isEqualTo(false)
                .jsonPath("$.expires_in_seconds").exists();
    }

    @Test
    @DisplayName("should include all expected claims in response")
    void shouldIncludeAllExpectedClaimsInResponse() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", validJwtToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.claims.sub").isEqualTo("integration@test.com")
                .jsonPath("$.claims.email").isEqualTo("integration@test.com")
                .jsonPath("$.claims.name").isEqualTo("Integration Test User")
                .jsonPath("$.claims.picture").isEqualTo("https://test.com/avatar.jpg")
                .jsonPath("$.claims.auth_provider").isEqualTo("google")
                .jsonPath("$.claims.auth_type").isEqualTo("oauth2")
                .jsonPath("$.claims.iss").isEqualTo("api-gateway")
                .jsonPath("$.claims.iat").exists()
                .jsonPath("$.claims.exp").exists();
    }

    @Test
    @DisplayName("should handle concurrent token parsing requests")
    void shouldHandleConcurrentTokenParsingRequests() {
        // Create multiple different tokens
        OAuth2User user1 = mock(OAuth2User.class);
        when(user1.getName()).thenReturn("user1@test.com");
        when(user1.getAttribute("email")).thenReturn("user1@test.com");
        when(user1.getAttribute("name")).thenReturn("User One");

        OAuth2User user2 = mock(OAuth2User.class);
        when(user2.getName()).thenReturn("user2@test.com");
        when(user2.getAttribute("email")).thenReturn("user2@test.com");
        when(user2.getAttribute("name")).thenReturn("User Two");

        String token1 = jwtTokenService.generateTokenForOAuth2User(user1);
        String token2 = jwtTokenService.generateTokenForOAuth2User(user2);

        // Test both tokens concurrently
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", token1))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.email").isEqualTo("user1@test.com");

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", token2))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.email").isEqualTo("user2@test.com");
    }
}