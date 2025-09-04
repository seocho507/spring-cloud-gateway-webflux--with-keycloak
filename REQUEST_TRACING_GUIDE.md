# 🔍 Request Tracing System Guide

## 📋 개요

Gateway에서 모든 웹 요청에 대해 고유한 Request ID를 부여하고, 이를 통해 로그 추적이 가능한 시스템을 구현했습니다.

## 🏗️ 아키텍처

### 1. 🔗 Auth Service = Keycloak 확인

```mermaid
graph TB
    User[👤 Client] --> Nginx[🌐 Nginx:80]
    Nginx --> Gateway[🛡️ Gateway:8080]
    Gateway --> Redis[(📦 Redis Session Cache)]
    Gateway --> Keycloak[🔐 Keycloak:8090 Auth Service]
    Keycloak --> KC_DB[(🗄️ PostgreSQL)]
    
    subgraph "Request Flow"
        Gateway --> RF[RequestTracingFilter]
        RF --> Services[Business Services]
        Services --> Redis
    end
```

### 2. 🎯 Request Tracing 컴포넌트

| 컴포넌트 | 역할 | 위치 |
|---------|------|------|
| **RequestTracingFilter** | 모든 요청 인터셉트, Request ID 생성 | `filter/RequestTracingFilter.java` |
| **RequestContextHolder** | Reactor Context에서 정보 추출 | `util/RequestContextHolder.java` |
| **logback-spring.xml** | 구조화된 로깅 설정 | `resources/logback-spring.xml` |
| **TracingExampleController** | 사용 예시 | `controller/TracingExampleController.java` |

## 🔍 Request ID 생성 및 전파

### A. Request ID 형식
```
REQ-{timestamp}-{8자리UUID}
예: REQ-1693737600000-a1b2c3d4
```

### B. 전파 방식
1. **HTTP 헤더**: `X-Request-ID`
2. **Reactor Context**: 비동기 환경에서 전파
3. **로그 포맷**: `[req:REQUEST_ID]` 형태로 표시

## 🚀 사용법

### 1. 기본 사용 - Service 레이어

```java
@Service
public class YourService {
    
    public Mono<Result> doSomething() {
        return RequestContextHolder.getRequestId()
            .doOnNext(requestId -> 
                log.info("[req:{}] Processing started", requestId))
            .flatMap(requestId -> {
                // 비즈니스 로직
                return processBusinessLogic();
            });
    }
}
```

### 2. 구조화된 로깅

```java
public Mono<Result> complexOperation() {
    return RequestContextHolder.createStructuredLog("Operation Started", "User data processing")
        .doOnNext(logMsg -> log.info(logMsg))
        .then(performOperation())
        .flatMap(result -> 
            RequestContextHolder.getProcessingTime()
                .doOnNext(time -> 
                    log.info("[req:{}] Operation completed in {}ms", 
                            requestId, time))
                .then(Mono.just(result))
        );
}
```

### 3. 컨텍스트 정보 활용

```java
// 요청 정보 종합 활용
return Mono.zip(
        RequestContextHolder.getRequestId(),
        RequestContextHolder.getClientIp(),
        RequestContextHolder.getHttpMethod(),
        RequestContextHolder.getProcessingTime()
    ).map(tuple -> {
        String requestId = tuple.getT1();
        String clientIp = tuple.getT2();
        String method = tuple.getT3();
        Long processingTime = tuple.getT4();
        
        log.info("[req:{}] {} from {} completed in {}ms", 
                requestId, method, clientIp, processingTime);
        
        return result;
    });
```

## 🧪 테스트 예시

### 1. 기본 Request ID 테스트

```bash
# 자동 생성된 Request ID
curl http://localhost:8080/api/trace/example

# 커스텀 Request ID
curl -H "X-Request-ID: custom-123" http://localhost:8080/api/trace/example
```

### 2. 세션 추적 테스트

```bash
curl http://localhost:8080/api/trace/session/test-session-id
```

### 3. 에러 상황 추적 테스트

```bash
curl http://localhost:8080/api/trace/error
```

### 4. 클라이언트 정보 테스트

```bash
curl -H "User-Agent: CustomClient/1.0" \
     -H "X-Forwarded-For: 203.0.113.195" \
     http://localhost:8080/api/trace/client-info
```

## 📊 로그 출력 예시

### 로컬 환경 (일반 텍스트)
```
2024-09-02 18:00:00.123 [reactor-http-nio-2] INFO  c.s.gateway.filter.RequestTracingFilter - [req:REQ-1693737600000-a1b2c3d4] 🚀 Request Start - GET /api/trace/example from 127.0.0.1 | User-Agent: curl/7.68.0
2024-09-02 18:00:00.145 [reactor-http-nio-2] INFO  c.s.gateway.controller.TracingExampleController - [req:REQ-1693737600000-a1b2c3d4] 📍 Basic tracing example started
2024-09-02 18:00:00.167 [reactor-http-nio-2] INFO  c.s.gateway.controller.TracingExampleController - [req:REQ-1693737600000-a1b2c3d4] Business Logic Complete - GET /api/trace/example | Client: 127.0.0.1 | Time: 44ms | Details: Success
2024-09-02 18:00:00.178 [reactor-http-nio-2] INFO  c.s.gateway.filter.RequestTracingFilter - [req:REQ-1693737600000-a1b2c3d4] ✅ Request Complete - GET /api/trace/example | Status: SUCCESS
```

### Docker 환경 (JSON 구조화)
```json
{
  "@timestamp": "2024-09-02T18:00:00.123Z",
  "level": "INFO",
  "message": "[req:REQ-1693737600000-a1b2c3d4] 🚀 Request Start - GET /api/trace/example",
  "logger_name": "c.s.gateway.filter.RequestTracingFilter",
  "service": "gateway",
  "environment": "docker",
  "instance": "msa-gateway",
  "trace_id": "64c8c5a4d7e2f1a3",
  "span_id": "9b7d6e3a2c1f8e4d"
}
```

## 🔧 구성 옵션

### RequestTracingFilter 설정

```java
// 우선순위 변경 (현재: HIGHEST_PRECEDENCE + 1)
private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

// Request ID 헤더 이름 변경
private static final String REQUEST_ID_HEADER = "X-Request-ID";

// Context Key 변경
private static final String REQUEST_ID_KEY = "requestId";
```

### Logback 설정 (logback-spring.xml)

```xml
<!-- 로그 레벨 조정 -->
<logger name="com.seocho507.gateway.filter.RequestTracingFilter" level="DEBUG"/>

<!-- 파일 크기 및 보관 기간 조정 -->
<maxFileSize>100MB</maxFileSize>
<maxHistory>30</maxHistory>
<totalSizeCap>3GB</totalSizeCap>
```

## 🎯 실제 적용 시나리오

### 1. 사용자 인증 과정 추적

```
[req:REQ-123] 🚀 Request Start - POST /oauth2/authorization/keycloak
[req:REQ-123] 🔐 Keycloak redirect initiated
[req:REQ-123] 📦 Session created in Redis: session-456
[req:REQ-123] ✅ Request Complete - redirect to Keycloak
```

### 2. 세션 검증 과정 추적

```
[req:REQ-124] 🚀 Request Start - GET /api/user/profile
[req:REQ-124] 🔍 Session validation started: session-456
[req:REQ-124] 📦 Redis cache hit: session-456
[req:REQ-124] ✅ Session valid, user: john.doe@example.com
[req:REQ-124] ✅ Request Complete - GET /api/user/profile
```

### 3. 에러 상황 추적

```
[req:REQ-125] 🚀 Request Start - GET /api/secure/data
[req:REQ-125] 🔍 Session validation started: expired-session
[req:REQ-125] ❌ Session expired: expired-session
[req:REQ-125] 🔄 HTTP fallback to Keycloak
[req:REQ-125] ❌ Keycloak validation failed: 401 Unauthorized
[req:REQ-125] ❌ Request Error - GET /api/secure/data | Error: Unauthorized
```

## 🔄 MSA 환경에서의 Request ID 전파

### Downstream Service 호출

```java
@Service
public class ExternalServiceClient {
    
    public Mono<Result> callDownstreamService() {
        return RequestContextHolder.getRequestId()
            .flatMap(requestId -> 
                webClient.get()
                    .uri("/downstream/api")
                    .header("X-Request-ID", requestId)  // Request ID 전파
                    .retrieve()
                    .bodyToMono(Result.class)
                    .doOnNext(result -> 
                        log.info("[req:{}] Downstream call completed", requestId))
            );
    }
}
```

## 📈 성능 고려사항

1. **필터 우선순위**: HIGHEST_PRECEDENCE + 1로 설정하여 가장 먼저 실행
2. **Reactor Context**: 메모리 오버헤드 최소화
3. **로그 레벨**: 운영 환경에서는 INFO 레벨 권장
4. **Request ID 포맷**: UUID 전체보다 8자리 부분으로 성능 최적화

이제 모든 HTTP 요청이 고유한 Request ID를 가지게 되어, 로그 추적 및 디버깅이 훨씬 쉬워집니다!