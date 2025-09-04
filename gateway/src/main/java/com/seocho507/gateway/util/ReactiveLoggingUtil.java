package com.seocho507.gateway.util;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;
import reactor.util.context.ContextView;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Function;

/**
 * 리액티브 스트림을 위한 중앙화된 로깅 유틸리티
 *
 * 컨텍스트 기반 선택적 로깅을 제공하여 성능과 디버깅의 균형을 맞춤
 *
 * @author seocho507 with CLAUDE CODE
 * @since 1.0.0
 */
@Slf4j
@Component
public class ReactiveLoggingUtil {

    public enum LogLevel {
        TRACE, DEBUG, INFO, WARN, ERROR, NONE
    }

    public enum OperationType {
        CRITICAL,      // 결제, 인증 등 중요 작업
        BUSINESS,      // 일반 비즈니스 로직
        QUERY,         // 조회 작업
        BACKGROUND     // 백그라운드 작업
    }

    /**
     * Mono에 대한 컨텍스트 기반 로깅 적용
     *
     * @param mono 대상 Mono
     * @param operationName 작업 이름
     * @param type 작업 유형
     * @return 로깅이 적용된 Mono
     */
    public <T> Mono<T> withLogging(Mono<T> mono, String operationName, OperationType type) {
        return Mono.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault("requestId", "unknown");
            LogLevel logLevel = determineLogLevel(type, ctx);
            Instant startTime = Instant.now();

            if (logLevel == LogLevel.NONE) {
                return mono;
            }

            return mono
                .doOnSubscribe(subscription -> {
                    if (shouldLog(LogLevel.DEBUG, logLevel)) {
                        log.debug("[{}] Starting: {}", requestId, operationName);
                    }
                })
                .doOnSuccess(result -> {
                    if (type == OperationType.CRITICAL || shouldLog(LogLevel.INFO, logLevel)) {
                        Duration duration = Duration.between(startTime, Instant.now());
                        log.info("[{}] Completed: {} in {}ms",
                                requestId, operationName, duration.toMillis());
                    }
                })
                .doOnError(error -> {
                    Duration duration = Duration.between(startTime, Instant.now());
                    log.error("[{}] Failed: {} after {}ms - {}",
                            requestId, operationName, duration.toMillis(), error.getMessage());
                })
                .doOnCancel(() -> {
                    if (shouldLog(LogLevel.WARN, logLevel)) {
                        log.warn("[{}] Cancelled: {}", requestId, operationName);
                    }
                });
        });
    }

    /**
     * Flux에 대한 컨텍스트 기반 로깅 적용
     *
     * @param flux 대상 Flux
     * @param operationName 작업 이름
     * @param type 작업 유형
     * @param logFrequency 로그 출력 빈도 (n개마다 로깅)
     * @return 로깅이 적용된 Flux
     */
    public <T> Flux<T> withLogging(Flux<T> flux, String operationName,
                                   OperationType type, int logFrequency) {
        return Flux.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault("requestId", "unknown");
            LogLevel logLevel = determineLogLevel(type, ctx);

            if (logLevel == LogLevel.NONE) {
                return flux;
            }

            return flux
                .index()
                .doOnNext(indexed -> {
                    long index = indexed.getT1();
                    if (index % logFrequency == 0 && shouldLog(LogLevel.INFO, logLevel)) {
                        log.info("[{}] Processing: {} - item #{}",
                                requestId, operationName, index);
                    }
                })
                .map(indexed -> indexed.getT2())
                .doOnError(error -> {
                    log.error("[{}] Stream failed: {} - {}",
                            requestId, operationName, error.getMessage());
                })
                .doOnComplete(() -> {
                    if (shouldLog(LogLevel.INFO, logLevel)) {
                        log.info("[{}] Stream completed: {}", requestId, operationName);
                    }
                });
        });
    }

    /**
     * 조건부 로깅 래퍼
     * 특정 조건을 만족할 때만 로깅
     *
     * @param mono 대상 Mono
     * @param operationName 작업 이름
     * @param shouldLog 로깅 여부를 결정하는 함수
     * @return 조건부 로깅이 적용된 Mono
     */
    public <T> Mono<T> withConditionalLogging(Mono<T> mono, String operationName,
                                              Function<T, Boolean> shouldLog) {
        return Mono.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault("requestId", "unknown");

            return mono
                .doOnSuccess(result -> {
                    if (result != null && shouldLog.apply(result)) {
                        log.info("[{}] {} - Condition met", requestId, operationName);
                    }
                })
                .doOnError(error -> {
                    log.error("[{}] {} - Error: {}",
                            requestId, operationName, error.getMessage());
                });
        });
    }

    /**
     * 성능 측정과 함께 로깅
     *
     * @param mono 대상 Mono
     * @param operationName 작업 이름
     * @param thresholdMs 임계값 (밀리초)
     * @return 성능 로깅이 적용된 Mono
     */
    public <T> Mono<T> withPerformanceLogging(Mono<T> mono, String operationName,
                                              long thresholdMs) {
        return Mono.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault("requestId", "unknown");
            Instant startTime = Instant.now();

            return mono
                .doOnSuccess(result -> {
                    Duration duration = Duration.between(startTime, Instant.now());
                    if (duration.toMillis() > thresholdMs) {
                        log.warn("[{}] Slow operation: {} took {}ms (threshold: {}ms)",
                                requestId, operationName, duration.toMillis(), thresholdMs);
                    }
                })
                .doOnError(error -> {
                    Duration duration = Duration.between(startTime, Instant.now());
                    log.error("[{}] Operation failed: {} after {}ms",
                            requestId, operationName, duration.toMillis(), error);
                });
        });
    }

    /**
     * 작업 유형과 컨텍스트에 따른 로그 레벨 결정
     */
    private LogLevel determineLogLevel(OperationType type, ContextView ctx) {
        // 컨텍스트에 명시적 로그 레벨이 있으면 우선 사용
        LogLevel contextLevel = ctx.getOrDefault("logLevel", null);
        if (contextLevel != null) {
            return contextLevel;
        }

        // 작업 유형에 따른 기본 로그 레벨
        return switch (type) {
            case CRITICAL -> LogLevel.INFO;
            case BUSINESS -> LogLevel.INFO;
            case QUERY -> LogLevel.DEBUG;
            case BACKGROUND -> LogLevel.DEBUG;
        };
    }

    /**
     * 로그 레벨 비교하여 로깅 여부 결정
     */
    private boolean shouldLog(LogLevel required, LogLevel current) {
        return current.ordinal() <= required.ordinal();
    }
}