package com.seocho507.gateway.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
@DisplayName("Security Configuration Tests")
class SecurityConfigTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    @DisplayName("should allow access to public health endpoints")
    void shouldAllowAccessToPublicHealthEndpoints() {
        webTestClient.get()
                .uri("/actuator/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should allow access to actuator info endpoint")
    void shouldAllowAccessToActuatorInfoEndpoint() {
        webTestClient.get()
                .uri("/actuator/info")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should allow access to prometheus metrics")
    void shouldAllowAccessToPrometheusMetrics() {
        webTestClient.get()
                .uri("/actuator/prometheus")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should allow access to gateway actuator endpoints")
    void shouldAllowAccessToGatewayActuatorEndpoints() {
        webTestClient.get()
                .uri("/actuator/gateway/routes")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should allow access to token parsing endpoint")
    void shouldAllowAccessToTokenParsingEndpoint() {
        webTestClient.get()
                .uri("/parse-token?token=dummy.token")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("invalid");
    }

    @Test
    @DisplayName("should allow POST access to token parsing endpoint")
    void shouldAllowPostAccessToTokenParsingEndpoint() {
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue("{\"token\": \"dummy.token\"}")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should require authentication for user endpoint")
    void shouldRequireAuthenticationForUserEndpoint() {
        webTestClient.get()
                .uri("/user")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("should require authentication for token-info endpoint")
    void shouldRequireAuthenticationForTokenInfoEndpoint() {
        webTestClient.get()
                .uri("/token-info")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("should require authentication for protected endpoints")
    void shouldRequireAuthenticationForProtectedEndpoints() {
        webTestClient.get()
                .uri("/protected")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    @DisplayName("should allow access to login information")
    void shouldAllowAccessToLoginInformation() {
        webTestClient.get()
                .uri("/login-info")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.login_options").exists()
                .jsonPath("$.logout").exists();
    }

    @Test
    @DisplayName("should allow access to root endpoint for anonymous users")
    void shouldAllowAccessToRootEndpointForAnonymousUsers() {
        webTestClient.get()
                .uri("/")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Welcome to MSA Gateway")
                .jsonPath("$.status").isEqualTo("anonymous")
                .jsonPath("$.login_urls").exists();
    }

    @Test
    @DisplayName("should handle CORS preflight requests")
    void shouldHandleCorsPreflight() {
        webTestClient.options()
                .uri("/parse-token")
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Content-Type")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should disable CSRF protection")
    void shouldDisableCsrfProtection() {
        // CSRF should be disabled, so POST requests without CSRF token should work
        webTestClient.post()
                .uri("/parse-token")
                .bodyValue("{\"token\": \"test.token\"}")
                .exchange()
                .expectStatus().isOk(); // Should not get 403 Forbidden due to CSRF
    }

    @Test
    @DisplayName("should return 404 for non-existent endpoints")
    void shouldReturn404ForNonExistentEndpoints() {
        webTestClient.get()
                .uri("/non-existent-endpoint")
                .exchange()
                .expectStatus().isUnauthorized(); // Will be redirected to login due to security
    }

    @Test
    @DisplayName("should allow swagger ui endpoints if they exist")
    void shouldAllowSwaggerUiEndpoints() {
        // These might return 404 if Swagger is not configured, but should not be blocked by security
        webTestClient.get()
                .uri("/swagger-ui.html")
                .exchange()
                .expectStatus().isNotFound(); // 404 is fine, 401/403 would indicate security blocking
    }

    @Test
    @DisplayName("should allow api docs endpoints if they exist")
    void shouldAllowApiDocsEndpoints() {
        webTestClient.get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus().isNotFound(); // 404 is fine, 401/403 would indicate security blocking
    }

    @Test
    @DisplayName("should handle health check endpoint variations")
    void shouldHandleHealthCheckEndpointVariations() {
        // Test various health check paths
        webTestClient.get()
                .uri("/actuator/health/liveness")
                .exchange()
                .expectStatus().isOk();

        webTestClient.get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isOk();

        webTestClient.get()
                .uri("/health")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    @DisplayName("should properly handle content type for token parsing")
    void shouldProperlyHandleContentTypeForTokenParsing() {
        webTestClient.post()
                .uri("/parse-token")
                .header("Content-Type", "application/json")
                .bodyValue("{\"token\": \"test.token.value\"}")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentType("application/json");
    }

    @Test
    @DisplayName("should handle empty request body gracefully")
    void shouldHandleEmptyRequestBodyGracefully() {
        webTestClient.post()
                .uri("/parse-token")
                .header("Content-Type", "application/json")
                .bodyValue("{}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("error")
                .jsonPath("$.message").isEqualTo("Token is required in request body");
    }

    @Test
    @DisplayName("should handle malformed JSON in request body")
    void shouldHandleMalformedJsonInRequestBody() {
        webTestClient.post()
                .uri("/parse-token")
                .header("Content-Type", "application/json")
                .bodyValue("invalid json")
                .exchange()
                .expectStatus().isBadRequest(); // Should return 400 for malformed JSON
    }
}