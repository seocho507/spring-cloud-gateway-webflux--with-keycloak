package com.seocho507.gateway.util;

import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;

/**
 * 🎯 Request Context Holder
 *
 * Reactor Context에서 Request ID, User ID 등의 요청 컨텍스트를 추출하는 유틸리티
 *
 * 📋 기능:
 * - Request ID 추출
 * - User ID 추출
 * - Session ID 추출
 * - 요청 시작 시간 추출
 * - 클라이언트 정보 추출
 *
 * 🎯 사용법:
 * ```java
 * // Service나 Controller에서 사용
 * return RequestContextHolder.getRequestId()
 *     .flatMap(requestId -> {
 *         log.info("[req:{}] Processing business logic", requestId);
 *         return businessLogic();
 *     });
 * ```
 *
 * @author seocho507 with CLAUDE CODE
 * @since 1.0.0
 */
@Slf4j
public class RequestContextHolder {

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🎯 Context Keys (RequestTracingFilter와 동일해야 함)
    // ═══════════════════════════════════════════════════════════════════════════════════════

    private static final String REQUEST_ID_KEY = "requestId";
    private static final String USER_ID_KEY = "userId";
    private static final String SESSION_ID_KEY = "sessionId";
    private static final String START_TIME_KEY = "startTime";
    private static final String METHOD_KEY = "method";
    private static final String PATH_KEY = "path";
    private static final String CLIENT_IP_KEY = "clientIp";

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🔍 Context Extraction Methods
    // ═══════════════════════════════════════════════════════════════════════════════════════

    /**
     * 현재 요청의 Request ID 추출
     *
     * @return Request ID를 포함한 Mono
     */
    public static Mono<String> getRequestId() {
        return Mono.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault(REQUEST_ID_KEY, "UNKNOWN");
            return Mono.just(requestId);
        });
    }

    /**
     * 현재 요청의 User ID 추출
     *
     * @return User ID를 포함한 Mono (없으면 empty)
     */
    public static Mono<String> getUserId() {
        return Mono.deferContextual(ctx -> {
            if (ctx.hasKey(USER_ID_KEY)) {
                return Mono.just(ctx.get(USER_ID_KEY));
            }
            return Mono.empty();
        });
    }

    /**
     * 현재 요청의 Session ID 추출
     *
     * @return Session ID를 포함한 Mono (없으면 empty)
     */
    public static Mono<String> getSessionId() {
        return Mono.deferContextual(ctx -> {
            if (ctx.hasKey(SESSION_ID_KEY)) {
                return Mono.just(ctx.get(SESSION_ID_KEY));
            }
            return Mono.empty();
        });
    }

    /**
     * 요청 처리 시간 계산
     *
     * @return 처리 시간(ms)를 포함한 Mono
     */
    public static Mono<Long> getProcessingTime() {
        return Mono.deferContextual(ctx -> {
            Long startTime = ctx.getOrDefault(START_TIME_KEY, System.currentTimeMillis());
            long processingTime = System.currentTimeMillis() - startTime;
            return Mono.just(processingTime);
        });
    }

    /**
     * HTTP 메서드 추출
     *
     * @return HTTP 메서드를 포함한 Mono
     */
    public static Mono<String> getHttpMethod() {
        return Mono.deferContextual(ctx -> {
            String method = ctx.getOrDefault(METHOD_KEY, "UNKNOWN");
            return Mono.just(method);
        });
    }

    /**
     * 요청 경로 추출
     *
     * @return 요청 경로를 포함한 Mono
     */
    public static Mono<String> getRequestPath() {
        return Mono.deferContextual(ctx -> {
            String path = ctx.getOrDefault(PATH_KEY, "UNKNOWN");
            return Mono.just(path);
        });
    }

    /**
     * 클라이언트 IP 주소 추출
     *
     * @return 클라이언트 IP를 포함한 Mono
     */
    public static Mono<String> getClientIp() {
        return Mono.deferContextual(ctx -> {
            String clientIp = ctx.getOrDefault(CLIENT_IP_KEY, "UNKNOWN");
            return Mono.just(clientIp);
        });
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🎯 Convenience Methods
    // ═══════════════════════════════════════════════════════════════════════════════════════

    /**
     * 현재 요청 컨텍스트로 로그 메시지 포맷팅
     *
     * @param message 로그 메시지
     * @return 포맷된 로그 메시지를 포함한 Mono
     */
    public static Mono<String> formatLogMessage(String message) {
        return getRequestId()
                .map(requestId -> String.format("[req:%s] %s", requestId, message));
    }

    /**
     * 요청 컨텍스트 정보를 포함한 구조화된 로그 생성
     *
     * @param action 수행 중인 작업
     * @param details 추가 상세 정보
     * @return 구조화된 로그 메시지를 포함한 Mono
     */
    public static Mono<String> createStructuredLog(String action, String details) {
        return Mono.zip(
                getRequestId(),
                getHttpMethod(),
                getRequestPath(),
                getClientIp(),
                getProcessingTime()
        ).map(tuple -> {
            String requestId = tuple.getT1();
            String method = tuple.getT2();
            String path = tuple.getT3();
            String clientIp = tuple.getT4();
            Long processingTime = tuple.getT5();

            return String.format(
                "[req:%s] %s - %s %s | Client: %s | Time: %dms | Details: %s",
                requestId, action, method, path, clientIp, processingTime, details
            );
        });
    }

    /**
     * 요청 컨텍스트가 있는지 확인
     *
     * @return 컨텍스트 존재 여부를 포함한 Mono
     */
    public static Mono<Boolean> hasRequestContext() {
        return Mono.deferContextual(ctx ->
            Mono.just(ctx.hasKey(REQUEST_ID_KEY))
        );
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🔄 Context Enhancement Methods
    // ═══════════════════════════════════════════════════════════════════════════════════════

    /**
     * 현재 컨텍스트에 User ID 추가
     *
     * @param userId 사용자 ID
     * @return User ID가 추가된 컨텍스트
     */
    public static Mono<Void> setUserId(String userId) {
        return Mono.<Void>empty()
                .contextWrite(context -> context.put(USER_ID_KEY, userId));
    }

    /**
     * 현재 컨텍스트에 Session ID 추가
     *
     * @param sessionId 세션 ID
     * @return Session ID가 추가된 컨텍스트
     */
    public static Mono<Void> setSessionId(String sessionId) {
        return Mono.<Void>empty()
                .contextWrite(context -> context.put(SESSION_ID_KEY, sessionId));
    }
}