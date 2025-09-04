package com.seocho507.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import java.util.UUID;

/**
 * 🔍 Request Tracing Filter
 *
 * 모든 웹 요청에 고유한 Request ID를 부여하고 MDC에 설정하여
 * 로그 추적이 가능하도록 하는 필터
 *
 * 📋 기능:
 * - 모든 HTTP 요청에 고유 Request ID 생성
 * - X-Request-ID 헤더를 통한 외부 Request ID 수용
 * - Reactor Context를 통한 비동기 환경에서의 Request ID 전파
 * - 응답 헤더에 Request ID 포함
 * - 구조화된 로깅 지원
 *
 * 🎯 사용법:
 * 1. 자동으로 모든 요청에 적용됨
 * 2. 로그에서 [req:REQUEST_ID] 형태로 표시
 * 3. 클라이언트는 X-Request-ID 헤더로 Request ID 확인 가능
 *
 * @author seocho507 with CLAUDE CODE
 * @since 1.0.0
 */
@Slf4j
@Component
public class RequestTracingFilter implements WebFilter, Ordered {

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🎯 Constants
    // ═══════════════════════════════════════════════════════════════════════════════════════

    private static final String REQUEST_ID_HEADER = "X-Request-ID";
    private static final String REQUEST_ID_KEY = "requestId";
    private static final String USER_ID_KEY = "userId";
    private static final String SESSION_ID_KEY = "sessionId";

    // 필터 우선순위 설정 (가장 먼저 실행되도록)
    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🔄 Main Filter Logic
    // ═══════════════════════════════════════════════════════════════════════════════════════

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();

        // 1. Request ID 생성 또는 기존 헤더에서 추출
        String requestId = extractOrGenerateRequestId(request);

        // 2. Request 정보 추출
        String method = request.getMethod().name();
        String path = request.getPath().pathWithinApplication().value();
        String clientIp = getClientIpAddress(request);
        String userAgent = request.getHeaders().getFirst("User-Agent");

        // 3. 요청 시작 로깅
        log.info("[req:{}] 🚀 Request Start - {} {} from {} | User-Agent: {}",
                requestId, method, path, clientIp, userAgent);

        // 4. 응답 헤더에 Request ID 추가
        exchange.getResponse().getHeaders().add(REQUEST_ID_HEADER, requestId);

        // 5. Reactor Context에 Request ID 설정하여 하위 컴포넌트에서 사용 가능하도록 함
        return chain.filter(exchange)
                .contextWrite(Context.of(
                    REQUEST_ID_KEY, requestId,
                    "startTime", System.currentTimeMillis(),
                    "method", method,
                    "path", path,
                    "clientIp", clientIp
                ))
                .doOnSuccess(result -> logRequestCompletion(requestId, method, path, "SUCCESS"))
                .doOnError(error -> logRequestError(requestId, method, path, error))
                .doFinally(signalType -> {
                    // 요청 완료 시 추가 정리 작업 가능
                });
    }

    // ═══════════════════════════════════════════════════════════════════════════════════════
    // 🔧 Helper Methods
    // ═══════════════════════════════════════════════════════════════════════════════════════

    /**
     * Request ID 추출 또는 생성
     *
     * @param request HTTP 요청 객체
     * @return Request ID
     */
    private String extractOrGenerateRequestId(ServerHttpRequest request) {
        String existingRequestId = request.getHeaders().getFirst(REQUEST_ID_HEADER);

        if (existingRequestId != null && !existingRequestId.trim().isEmpty()) {
            log.debug("Using existing Request ID from header: {}", existingRequestId);
            return existingRequestId;
        }

        // UUID 기반 Request ID 생성 (타임스탬프 포함으로 정렬 가능)
        String requestId = generateRequestId();
        log.debug("Generated new Request ID: {}", requestId);
        return requestId;
    }

    /**
     * 고유한 Request ID 생성
     *
     * @return 생성된 Request ID
     */
    private String generateRequestId() {
        return String.format("REQ-%d-%s",
                System.currentTimeMillis(),
                UUID.randomUUID().toString().substring(0, 8));
    }

    /**
     * 클라이언트 IP 주소 추출
     * 프록시 환경을 고려하여 실제 클라이언트 IP를 추출
     *
     * @param request HTTP 요청 객체
     * @return 클라이언트 IP 주소
     */
    private String getClientIpAddress(ServerHttpRequest request) {
        // 프록시 헤더들을 순서대로 확인
        String[] proxyHeaders = {
            "X-Forwarded-For",
            "X-Real-IP",
            "X-Originating-IP",
            "CF-Connecting-IP"  // Cloudflare
        };

        for (String header : proxyHeaders) {
            String ip = request.getHeaders().getFirst(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                // X-Forwarded-For는 comma로 구분된 IP 리스트일 수 있음
                if (ip.contains(",")) {
                    ip = ip.split(",")[0].trim();
                }
                return ip;
            }
        }

        // 프록시 헤더가 없으면 Remote Address 사용
        return request.getRemoteAddress() != null
            ? request.getRemoteAddress().getAddress().getHostAddress()
            : "unknown";
    }

    /**
     * 요청 완료 로깅
     *
     * @param requestId Request ID
     * @param method HTTP 메서드
     * @param path 요청 경로
     * @param status 완료 상태
     */
    private void logRequestCompletion(String requestId, String method, String path, String status) {
        log.info("[req:{}] ✅ Request Complete - {} {} | Status: {}",
                requestId, method, path, status);
    }

    /**
     * 요청 에러 로깅
     *
     * @param requestId Request ID
     * @param method HTTP 메서드
     * @param path 요청 경로
     * @param error 발생한 에러
     */
    private void logRequestError(String requestId, String method, String path, Throwable error) {
        log.error("[req:{}] ❌ Request Error - {} {} | Error: {}",
                requestId, method, path, error.getMessage(), error);
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}