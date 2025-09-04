package com.seocho507.gateway.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("JWT Token Service Tests")
class JwtTokenServiceTest {

    @InjectMocks
    private JwtTokenService jwtTokenService;

    private final String testSecret = "test-secret-key-that-is-long-enough-for-hs256-algorithm";
    private final Long testExpiration = 3600L;
    private final String testIssuer = "test-gateway";

    private OAuth2User mockOAuth2User;

    @BeforeEach
    void setUp() {
        // Set up service properties
        ReflectionTestUtils.setField(jwtTokenService, "jwtSecret", testSecret);
        ReflectionTestUtils.setField(jwtTokenService, "jwtExpiration", testExpiration);
        ReflectionTestUtils.setField(jwtTokenService, "jwtIssuer", testIssuer);
        
        // Set up mock OAuth2User for tests that need it
        mockOAuth2User = createMockOAuth2User("test@example.com", "Test User", "https://example.com/avatar.jpg");
    }

    private OAuth2User createMockOAuth2User(String email, String name, String picture) {
        OAuth2User mockUser = mock(OAuth2User.class);
        lenient().when(mockUser.getName()).thenReturn(email);
        lenient().when(mockUser.getAttribute("email")).thenReturn(email);
        lenient().when(mockUser.getAttribute("name")).thenReturn(name);
        lenient().when(mockUser.getAttribute("picture")).thenReturn(picture);
        return mockUser;
    }

    @Test
    @DisplayName("should generate valid JWT token for OAuth2 user")
    void shouldGenerateValidJwtTokenForOAuth2User() {
        // Given
        OAuth2User mockOAuth2User = createMockOAuth2User("test@example.com", "Test User", "https://example.com/avatar.jpg");

        // When
        String token = jwtTokenService.generateTokenForOAuth2User(mockOAuth2User);

        // Then
        assertThat(token).isNotNull();
        assertThat(token.split("\\.")).hasSize(3); // JWT has 3 parts

        // Verify token can be parsed
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(testSecret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseClaimsJws(token)
                .getBody();

        assertThat(claims.getSubject()).isEqualTo("test@example.com");
        assertThat(claims.getIssuer()).isEqualTo(testIssuer);
        assertThat(claims.get("email")).isEqualTo("test@example.com");
        assertThat(claims.get("name")).isEqualTo("Test User");
        assertThat(claims.get("picture")).isEqualTo("https://example.com/avatar.jpg");
        assertThat(claims.get("auth_provider")).isEqualTo("google");
        assertThat(claims.get("auth_type")).isEqualTo("oauth2");
    }

    @Test
    @DisplayName("should generate token with correct expiration time")
    void shouldGenerateTokenWithCorrectExpirationTime() {
        // Given
        Instant beforeGeneration = Instant.now();

        // When
        String token = jwtTokenService.generateTokenForOAuth2User(mockOAuth2User);

        // Then
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(testSecret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseClaimsJws(token)
                .getBody();

        Instant afterGeneration = Instant.now();

        assertThat(claims.getIssuedAt().toInstant()).isBetween(beforeGeneration.minusSeconds(1), afterGeneration.plusSeconds(1));
        assertThat(claims.getExpiration().toInstant()).isAfter(claims.getIssuedAt().toInstant());

        // Check expiration is approximately correct (within 5 seconds tolerance)
        long expectedExpiration = claims.getIssuedAt().getTime() / 1000 + testExpiration;
        long actualExpiration = claims.getExpiration().getTime() / 1000;
        assertThat(actualExpiration).isCloseTo(expectedExpiration, within(5L));
    }

    @Test
    @DisplayName("should validate and parse valid JWT token")
    void shouldValidateAndParseValidJwtToken() {
        // Given
        String token = jwtTokenService.generateTokenForOAuth2User(mockOAuth2User);

        // When
        Map<String, Object> parsedClaims = jwtTokenService.validateAndParseToken(token);

        // Then
        assertThat(parsedClaims).isNotNull();
        assertThat(parsedClaims.get("sub")).isEqualTo("test@example.com");
        assertThat(parsedClaims.get("iss")).isEqualTo(testIssuer);
        assertThat(parsedClaims.get("email")).isEqualTo("test@example.com");
        assertThat(parsedClaims.get("name")).isEqualTo("Test User");
        assertThat(parsedClaims.get("auth_provider")).isEqualTo("google");
        assertThat(parsedClaims.get("auth_type")).isEqualTo("oauth2");
        assertThat(parsedClaims.get("iat")).isNotNull();
        assertThat(parsedClaims.get("exp")).isNotNull();
    }

    @Test
    @DisplayName("should throw exception for invalid token")
    void shouldThrowExceptionForInvalidToken() {
        // Given
        String invalidToken = "invalid.jwt.token";

        // When & Then
        assertThatThrownBy(() -> jwtTokenService.validateAndParseToken(invalidToken))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Invalid JWT token");
    }

    @Test
    @DisplayName("should throw exception for expired token")
    void shouldThrowExceptionForExpiredToken() {
        // Given - Set very short expiration
        ReflectionTestUtils.setField(jwtTokenService, "jwtExpiration", -1L);
        String expiredToken = jwtTokenService.generateTokenForOAuth2User(mockOAuth2User);

        // Reset to normal expiration
        ReflectionTestUtils.setField(jwtTokenService, "jwtExpiration", testExpiration);

        // When & Then
        assertThatThrownBy(() -> jwtTokenService.validateAndParseToken(expiredToken))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Invalid JWT token");
    }

    @Test
    @DisplayName("should handle OAuth2User with null attributes gracefully")
    void shouldHandleOAuth2UserWithNullAttributesGracefully() {
        // Given
        OAuth2User userWithNulls = mock(OAuth2User.class);
        when(userWithNulls.getName()).thenReturn("test@example.com");
        when(userWithNulls.getAttribute("email")).thenReturn(null);
        when(userWithNulls.getAttribute("name")).thenReturn(null);
        when(userWithNulls.getAttribute("picture")).thenReturn(null);

        // When
        String token = jwtTokenService.generateTokenForOAuth2User(userWithNulls);

        // Then
        assertThat(token).isNotNull();

        Map<String, Object> claims = jwtTokenService.validateAndParseToken(token);
        assertThat(claims.get("sub")).isEqualTo("test@example.com");
        assertThat(claims.get("email")).isNull();
        assertThat(claims.get("name")).isNull();
        assertThat(claims.get("picture")).isNull();
    }

    @Test
    @DisplayName("should generate different tokens for different users")
    void shouldGenerateDifferentTokensForDifferentUsers() {
        // Given
        OAuth2User user1 = mock(OAuth2User.class);
        when(user1.getName()).thenReturn("user1@example.com");
        when(user1.getAttribute("email")).thenReturn("user1@example.com");
        when(user1.getAttribute("name")).thenReturn("User One");

        OAuth2User user2 = mock(OAuth2User.class);
        when(user2.getName()).thenReturn("user2@example.com");
        when(user2.getAttribute("email")).thenReturn("user2@example.com");
        when(user2.getAttribute("name")).thenReturn("User Two");

        // When
        String token1 = jwtTokenService.generateTokenForOAuth2User(user1);
        String token2 = jwtTokenService.generateTokenForOAuth2User(user2);

        // Then
        assertThat(token1).isNotEqualTo(token2);

        Map<String, Object> claims1 = jwtTokenService.validateAndParseToken(token1);
        Map<String, Object> claims2 = jwtTokenService.validateAndParseToken(token2);

        assertThat(claims1.get("email")).isEqualTo("user1@example.com");
        assertThat(claims2.get("email")).isEqualTo("user2@example.com");
        assertThat(claims1.get("name")).isEqualTo("User One");
        assertThat(claims2.get("name")).isEqualTo("User Two");
    }
}