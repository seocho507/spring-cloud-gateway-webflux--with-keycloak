package com.seocho507.gateway.controller;

import com.seocho507.gateway.service.UserSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@Slf4j
public class AdminController {

    private final UserSessionService userSessionService;
    private final ReactiveRedisTemplate<String, Object> redisTemplate;

    @GetMapping("/health")
    public Mono<ResponseEntity<Map<String, Object>>> healthCheck() {
        return Mono.fromCallable(() -> {
            Map<String, Object> response = new HashMap<>();
            response.put("status", "UP");
            response.put("timestamp", LocalDateTime.now());
            response.put("service", "Gateway Admin API");
            return ResponseEntity.ok(response);
        });
    }

    @GetMapping("/sessions/count")
    public Mono<ResponseEntity<Map<String, Object>>> getSessionCount() {
        return userSessionService.getActiveSessionCount()
                .map(count -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("activeSessionCount", count);
                    response.put("timestamp", LocalDateTime.now());
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to get session count", error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to get session count");
                    errorResponse.put("message", error.getMessage());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    @GetMapping("/sessions/list")
    public Mono<ResponseEntity<Map<String, Object>>> getActiveSessions() {
        return userSessionService.getActiveSessions()
                .collectList()
                .map(sessions -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("sessions", sessions);
                    response.put("count", sessions.size());
                    response.put("timestamp", LocalDateTime.now());
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to get active sessions", error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to get active sessions");
                    errorResponse.put("message", error.getMessage());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    @PostMapping("/sessions/cleanup")
    public Mono<ResponseEntity<Map<String, Object>>> cleanupExpiredSessions() {
        return userSessionService.cleanupExpiredSessions()
                .map(cleanedCount -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("cleanedSessions", cleanedCount);
                    response.put("timestamp", LocalDateTime.now());
                    response.put("message", "Expired sessions cleaned up successfully");
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to cleanup expired sessions", error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to cleanup expired sessions");
                    errorResponse.put("message", error.getMessage());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    @DeleteMapping("/sessions/{sessionId}")
    public Mono<ResponseEntity<Map<String, Object>>> deleteSession(@PathVariable String sessionId) {
        return userSessionService.deleteSession(sessionId)
                .map(success -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("sessionId", sessionId);
                    response.put("deleted", success);
                    response.put("timestamp", LocalDateTime.now());
                    response.put("message", success ? "Session deleted successfully" : "Session not found");
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to delete session: {}", sessionId, error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to delete session");
                    errorResponse.put("sessionId", sessionId);
                    errorResponse.put("message", error.getMessage());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    @GetMapping("/redis/info")
    public Mono<ResponseEntity<Map<String, Object>>> getRedisInfo() {
        return redisTemplate.getConnectionFactory()
                .getReactiveConnection()
                .ping()
                .map(pingResult -> {
                    Map<String, Object> response = new HashMap<>();
                    Map<String, String> basicInfo = new HashMap<>();
                    basicInfo.put("status", "connected");
                    basicInfo.put("ping", pingResult);
                    response.put("redisInfo", basicInfo);
                    response.put("timestamp", LocalDateTime.now());
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to get Redis info", error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to get Redis info");
                    errorResponse.put("message", error.getMessage());
                    errorResponse.put("timestamp", LocalDateTime.now());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    @GetMapping("/redis/keys")
    public Mono<ResponseEntity<Map<String, Object>>> getRedisKeys(@RequestParam(defaultValue = "*") String pattern) {
        return redisTemplate.keys(pattern)
                .collectList()
                .map(keys -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("keys", keys);
                    response.put("count", keys.size());
                    response.put("pattern", pattern);
                    response.put("timestamp", LocalDateTime.now());
                    return ResponseEntity.ok(response);
                })
                .onErrorResume(error -> {
                    log.error("Failed to get Redis keys with pattern: {}", pattern, error);
                    Map<String, Object> errorResponse = new HashMap<>();
                    errorResponse.put("error", "Failed to get Redis keys");
                    errorResponse.put("pattern", pattern);
                    errorResponse.put("message", error.getMessage());
                    errorResponse.put("timestamp", LocalDateTime.now());
                    return Mono.just(ResponseEntity.internalServerError().body(errorResponse));
                });
    }

    private Map<String, String> parseRedisInfo(String info) {
        Map<String, String> parsedInfo = new HashMap<>();
        if (info != null && !info.trim().isEmpty()) {
            String[] lines = info.split("\\r?\\n");
            for (String line : lines) {
                if (line.contains(":") && !line.startsWith("#")) {
                    String[] parts = line.split(":", 2);
                    if (parts.length == 2) {
                        parsedInfo.put(parts[0].trim(), parts[1].trim());
                    }
                }
            }
        }
        return parsedInfo;
    }
}