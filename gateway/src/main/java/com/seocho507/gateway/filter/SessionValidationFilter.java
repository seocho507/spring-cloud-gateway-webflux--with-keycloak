package com.seocho507.gateway.filter;

import com.seocho507.gateway.client.UserSessionClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
@Slf4j
public class SessionValidationFilter extends AbstractGatewayFilterFactory<SessionValidationFilter.Config> {

    private final UserSessionClient userSessionClient;

    public SessionValidationFilter(UserSessionClient userSessionClient) {
        super(Config.class);
        this.userSessionClient = userSessionClient;
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();

            // Skip validation for excluded paths
            if (isPathExcluded(request.getPath().value(), config.getExcludedPaths())) {
                log.debug("Skipping session validation for excluded path: {}", request.getPath().value());
                return chain.filter(exchange);
            }

            // Extract session ID from request
            String sessionId = userSessionClient.extractSessionId(request);

            if (sessionId == null || sessionId.trim().isEmpty()) {
                log.debug("No session ID found in request for path: {}", request.getPath().value());
                return handleUnauthorized(exchange.getResponse(), "No session ID provided");
            }

            // Validate session
            return userSessionClient.getCurrentUserContext(sessionId)
                    .flatMap(userContext -> {
                        log.debug("Session validated for user: {} ({})",
                                userContext.getUserId(), userContext.getEmail());

                        // Add user context to request headers for downstream services
                        ServerHttpRequest enhancedRequest = request.mutate()
                                .header("X-User-ID", userContext.getUserId())
                                .header("X-User-Email", userContext.getEmail())
                                .header("X-User-Name", userContext.getName())
                                .header("X-User-Roles", String.join(",",
                                        userContext.getRoles() != null ? userContext.getRoles() : List.of()))
                                .header("X-Auth-Provider", userContext.getAuthProvider())
                                .header("X-Session-ID", userContext.getSessionId())
                                .build();

                        return chain.filter(exchange.mutate()
                                .request(enhancedRequest)
                                .build());
                    })
                    .switchIfEmpty(Mono.defer(() -> {
                        log.warn("Invalid or expired session: {}", sessionId);
                        return handleUnauthorized(exchange.getResponse(), "Invalid or expired session");
                    }))
                    .onErrorResume(error -> {
                        log.error("Session validation error for session: {}", sessionId, error);
                        return handleUnauthorized(exchange.getResponse(), "Session validation failed");
                    });
        };
    }

    private boolean isPathExcluded(String path, List<String> excludedPaths) {
        if (excludedPaths == null || excludedPaths.isEmpty()) {
            return false;
        }

        return excludedPaths.stream()
                .anyMatch(excluded -> {
                    if (excluded.endsWith("**")) {
                        String prefix = excluded.substring(0, excluded.length() - 2);
                        return path.startsWith(prefix);
                    } else if (excluded.contains("*")) {
                        return path.matches(excluded.replace("*", ".*"));
                    } else {
                        return path.equals(excluded) || path.startsWith(excluded + "/");
                    }
                });
    }

    private Mono<Void> handleUnauthorized(ServerHttpResponse response, String message) {
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().add("Content-Type", MediaType.APPLICATION_JSON_VALUE);

        String jsonResponse = String.format(
                "{\"error\":\"Unauthorized\",\"message\":\"%s\",\"timestamp\":%d}",
                message, System.currentTimeMillis()
        );

        DataBuffer buffer = response.bufferFactory()
                .wrap(jsonResponse.getBytes(StandardCharsets.UTF_8));

        return response.writeWith(Mono.just(buffer));
    }

    public static class Config {
        private List<String> excludedPaths = List.of(
                "/",
                "/login-info",
                "/oauth2/**",
                "/login/**",
                "/logout",
                "/actuator/**",
                "/session/validate",
                "/parse-token"
        );

        public List<String> getExcludedPaths() {
            return excludedPaths;
        }

        public void setExcludedPaths(List<String> excludedPaths) {
            this.excludedPaths = excludedPaths;
        }
    }
}