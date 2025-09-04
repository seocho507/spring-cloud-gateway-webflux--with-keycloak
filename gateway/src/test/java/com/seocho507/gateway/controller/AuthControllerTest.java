package com.seocho507.gateway.controller;

import com.seocho507.gateway.service.JwtTokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@WebFluxTest(AuthController.class)
@DisplayName("Auth Controller Tests")
class AuthControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private JwtTokenService jwtTokenService;

    private OAuth2User mockOAuth2User;
    private OidcUser mockOidcUser;
    private Jwt mockJwt;

    @BeforeEach
    void setUp() {
        // Setup mock OAuth2User
        mockOAuth2User = mock(OAuth2User.class);
        when(mockOAuth2User.getName()).thenReturn("test@example.com");
        when(mockOAuth2User.getAttribute("name")).thenReturn("Test User");
        when(mockOAuth2User.getAttribute("email")).thenReturn("test@example.com");
        when(mockOAuth2User.getAttribute("picture")).thenReturn("https://example.com/avatar.jpg");

        Map<String, Object> attributes = new HashMap<>();
        attributes.put("name", "Test User");
        attributes.put("email", "test@example.com");
        attributes.put("picture", "https://example.com/avatar.jpg");
        when(mockOAuth2User.getAttributes()).thenReturn(attributes);

        // Setup mock OidcUser
        mockOidcUser = mock(OidcUser.class);
        when(mockOidcUser.getSubject()).thenReturn("oidc-user-123");
        when(mockOidcUser.getFullName()).thenReturn("OIDC Test User");
        when(mockOidcUser.getEmail()).thenReturn("oidc@example.com");
        when(mockOidcUser.getAttribute("preferred_username")).thenReturn("oidc_user");
        when(mockOidcUser.getGivenName()).thenReturn("OIDC");
        when(mockOidcUser.getFamilyName()).thenReturn("User");

        OidcIdToken mockIdToken = mock(OidcIdToken.class);
        when(mockIdToken.getTokenValue()).thenReturn("mock.id.token");
        when(mockOidcUser.getIdToken()).thenReturn(mockIdToken);

        Map<String, Object> oidcClaims = new HashMap<>();
        oidcClaims.put("sub", "oidc-user-123");
        oidcClaims.put("email", "oidc@example.com");
        oidcClaims.put("name", "OIDC Test User");
        when(mockOidcUser.getClaims()).thenReturn(oidcClaims);

        // Setup mock JWT
        mockJwt = mock(Jwt.class);
        when(mockJwt.getSubject()).thenReturn("jwt-user-123");
        when(mockJwt.getClaimAsString("preferred_username")).thenReturn("jwt_user");
        when(mockJwt.getClaimAsString("email")).thenReturn("jwt@example.com");
        when(mockJwt.getClaimAsString("name")).thenReturn("JWT Test User");
        when(mockJwt.getTokenValue()).thenReturn("mock.jwt.token");

        Map<String, Object> jwtClaims = new HashMap<>();
        jwtClaims.put("sub", "jwt-user-123");
        jwtClaims.put("email", "jwt@example.com");
        jwtClaims.put("name", "JWT Test User");
        when(mockJwt.getClaims()).thenReturn(jwtClaims);

        // Setup JWT service mock
        when(jwtTokenService.generateTokenForOAuth2User(any())).thenReturn("generated.jwt.token");
        Map<String, Object> parsedClaims = new HashMap<>();
        parsedClaims.put("sub", "test@example.com");
        parsedClaims.put("email", "test@example.com");
        parsedClaims.put("name", "Test User");
        parsedClaims.put("iss", "api-gateway");
        parsedClaims.put("iat", Instant.now().getEpochSecond());
        parsedClaims.put("exp", Instant.now().plusSeconds(3600).getEpochSecond());
        when(jwtTokenService.validateAndParseToken(anyString())).thenReturn(parsedClaims);
    }

    @Test
    @DisplayName("should return welcome message for anonymous user")
    void shouldReturnWelcomeMessageForAnonymousUser() {
        webTestClient.get()
                .uri("/")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Welcome to MSA Gateway")
                .jsonPath("$.status").isEqualTo("anonymous")
                .jsonPath("$.login_urls.keycloak").isEqualTo("/oauth2/authorization/keycloak")
                .jsonPath("$.login_urls.google").isEqualTo("/oauth2/authorization/google");
    }

    @Test
    @DisplayName("should return login information")
    void shouldReturnLoginInformation() {
        webTestClient.get()
                .uri("/login-info")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.login_options.keycloak.url").isEqualTo("/oauth2/authorization/keycloak")
                .jsonPath("$.login_options.google_direct.url").isEqualTo("/oauth2/authorization/google")
                .jsonPath("$.logout").isEqualTo("/logout")
                .jsonPath("$.user_info").isEqualTo("/user");
    }

    @Test
    @DisplayName("should parse valid JWT token via GET request")
    void shouldParseValidJwtTokenViaGetRequest() {
        String testToken = "valid.jwt.token";

        webTestClient.get()
                .uri("/parse-token?token=" + testToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.subject").isEqualTo("test@example.com")
                .jsonPath("$.email").isEqualTo("test@example.com")
                .jsonPath("$.name").isEqualTo("Test User")
                .jsonPath("$.issuer").isEqualTo("api-gateway");

        verify(jwtTokenService).validateAndParseToken(testToken);
    }

    @Test
    @DisplayName("should handle invalid JWT token via GET request")
    void shouldHandleInvalidJwtTokenViaGetRequest() {
        String invalidToken = "invalid.jwt.token";
        when(jwtTokenService.validateAndParseToken(invalidToken))
                .thenThrow(new RuntimeException("Invalid JWT token"));

        webTestClient.get()
                .uri("/parse-token?token=" + invalidToken)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error").isEqualTo("Invalid JWT token")
                .jsonPath("$.error_type").isEqualTo("RuntimeException");

        verify(jwtTokenService).validateAndParseToken(invalidToken);
    }

    @Test
    @DisplayName("should parse valid JWT token via POST request")
    void shouldParseValidJwtTokenViaPostRequest() {
        String testToken = "valid.jwt.token";

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", testToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid")
                .jsonPath("$.subject").isEqualTo("test@example.com")
                .jsonPath("$.email").isEqualTo("test@example.com")
                .jsonPath("$.name").isEqualTo("Test User")
                .jsonPath("$.issuer").isEqualTo("api-gateway");

        verify(jwtTokenService).validateAndParseToken(testToken);
    }

    @Test
    @DisplayName("should handle Bearer token prefix in POST request")
    void shouldHandleBearerTokenPrefixInPostRequest() {
        String tokenWithPrefix = "Bearer valid.jwt.token";

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", tokenWithPrefix))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("valid");

        verify(jwtTokenService).validateAndParseToken("valid.jwt.token");
    }

    @Test
    @DisplayName("should return error for missing token in POST request")
    void shouldReturnErrorForMissingTokenInPostRequest() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of())
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.message").isEqualTo("Token is required in request body");

        verify(jwtTokenService, never()).validateAndParseToken(anyString());
    }

    @Test
    @DisplayName("should return error for empty token in POST request")
    void shouldReturnErrorForEmptyTokenInPostRequest() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", ""))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.message").isEqualTo("Token is required in request body");

        verify(jwtTokenService, never()).validateAndParseToken(anyString());
    }

    @Test
    @DisplayName("should handle malformed JWT token gracefully")
    void shouldHandleMalformedJwtTokenGracefully() {
        String malformedToken = "malformed.token";
        when(jwtTokenService.validateAndParseToken(malformedToken))
                .thenThrow(new RuntimeException("JWT strings must contain exactly 2 period characters. Found: 1"));

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", malformedToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error_category").isEqualTo("malformed")
                .jsonPath("$.error_type").isEqualTo("RuntimeException");
    }

    @Test
    @DisplayName("should categorize expired token error")
    void shouldCategorizeExpiredTokenError() {
        String expiredToken = "expired.jwt.token";
        when(jwtTokenService.validateAndParseToken(expiredToken))
                .thenThrow(new RuntimeException("JWT expired at 2024-01-01T00:00:00Z"));

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", expiredToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error_category").isEqualTo("expired")
                .jsonPath("$.error_type").isEqualTo("RuntimeException");
    }

    @Test
    @DisplayName("should categorize signature validation error")
    void shouldCategorizeSignatureValidationError() {
        String invalidSignatureToken = "invalid.signature.token";
        when(jwtTokenService.validateAndParseToken(invalidSignatureToken))
                .thenThrow(new RuntimeException("JWT signature does not match"));

        webTestClient.post()
                .uri("/parse-token")
                .bodyValue(Map.of("token", invalidSignatureToken))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid")
                .jsonPath("$.error_category").isEqualTo("signature_invalid")
                .jsonPath("$.error_type").isEqualTo("RuntimeException");
    }
}