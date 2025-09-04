# Redis 기반 사용자 세션 관리 가이드

## 개요

Spring Boot MSA Gateway에 Redis 기반의 사용자 세션 관리 시스템이 구현되어 있습니다. 이 시스템은 OAuth2/OIDC 인증 후 사용자 세션을 생성하고, 다른 마이크로서비스에서 사용자 정보에 접근할 수 있도록 합니다.

## 주요 기능

- **세션 생성**: OAuth2/OIDC 인증 완료 후 자동 세션 생성
- **세션 검증**: Redis 직접 접근 또는 HTTP API를 통한 세션 검증
- **세션 갱신**: 마지막 접근 시간 업데이트 및 만료시간 연장
- **세션 무효화**: 개별 세션 또는 사용자 전체 세션 무효화
- **자동 정리**: 만료된 세션 자동 정리 기능
- **통계 조회**: 활성 세션 개수 및 사용자별 세션 조회

## 아키텍처

```
┌─────────────────┐    ┌─────────────────┐    ┌─────────────────┐
│   Front-end     │    │   API Gateway   │    │   Microservice  │
│                 │    │                 │    │                 │
│                 │───▶│ OAuth2/OIDC     │    │                 │
│                 │    │ Authentication  │    │                 │
│                 │    │                 │    │                 │
│                 │    │ SessionValidation│◀───│ UserSessionClient│
│                 │    │ Filter          │    │                 │
│                 │    │                 │    │                 │
└─────────────────┘    └─────────────────┘    └─────────────────┘
                                │
                                ▼
                       ┌─────────────────┐
                       │     Redis       │
                       │  Session Store  │
                       └─────────────────┘
```

## 환경 설정

### 1. 환경 변수 설정 (.env)

```bash
# Redis 설정
SPRING_DATA_REDIS_HOST=localhost
SPRING_DATA_REDIS_PORT=6379
REDIS_PASSWORD=your-secure-redis-password

# 세션 관리 설정
SESSION_TIMEOUT=3600           # 세션 만료시간 (초)
SESSION_CLEANUP_INTERVAL=300   # 정리 작업 주기 (초)
GATEWAY_BASE_URL=http://localhost:8080
```

### 2. application.yaml 설정

```yaml
spring:
  data:
    redis:
      host: ${SPRING_DATA_REDIS_HOST:localhost}
      port: ${SPRING_DATA_REDIS_PORT:6379}
      password: ${REDIS_PASSWORD}
      timeout: 2000ms
      lettuce:
        pool:
          max-active: 8
          max-idle: 8
  
  session:
    store-type: redis
    timeout: 30m

app:
  session:
    timeout: ${SESSION_TIMEOUT:3600}
    cleanup-interval: ${SESSION_CLEANUP_INTERVAL:300}
  gateway:
    base-url: ${GATEWAY_BASE_URL:http://localhost:8080}
```

## API 사용법

### 1. 세션 검증

```http
POST /session/validate
Content-Type: application/json

{
  "sessionId": "your-session-id"
}
```

**응답 (성공)**:
```json
{
  "valid": true,
  "userId": "user-123",
  "email": "user@example.com",
  "name": "User Name",
  "authProvider": "google",
  "roles": ["USER"],
  "expiresAt": "2024-01-01T12:00:00Z"
}
```

**응답 (실패)**:
```json
{
  "valid": false,
  "error": "Invalid or expired session"
}
```

### 2. 세션 정보 조회

```http
GET /session/{sessionId}
```

**응답**:
```json
{
  "status": "valid",
  "session": {
    "sessionId": "session-123",
    "userId": "user-123",
    "email": "user@example.com",
    "name": "User Name",
    "picture": "https://example.com/avatar.jpg",
    "authProvider": "google",
    "authType": "OAuth2",
    "roles": ["USER"],
    "createdAt": "2024-01-01T10:00:00Z",
    "lastAccessedAt": "2024-01-01T11:30:00Z",
    "expiresAt": "2024-01-01T12:00:00Z",
    "active": true
  }
}
```

### 3. 세션 갱신

```http
POST /session/{sessionId}/refresh
```

**응답**:
```json
{
  "status": "refreshed",
  "sessionId": "session-123",
  "expiresAt": "2024-01-01T13:00:00Z",
  "lastAccessedAt": "2024-01-01T12:00:00Z"
}
```

### 4. 세션 무효화

```http
DELETE /session/{sessionId}
```

**응답**:
```json
{
  "status": "invalidated",
  "sessionId": "session-123",
  "message": "Session successfully invalidated"
}
```

### 5. 사용자별 세션 조회

```http
GET /sessions/user/{userId}
```

**응답**:
```json
{
  "status": "success",
  "userId": "user-123",
  "activeSessionCount": 2,
  "sessions": [
    {
      "sessionId": "session-123",
      "createdAt": "2024-01-01T10:00:00Z",
      "lastAccessedAt": "2024-01-01T11:30:00Z",
      "expiresAt": "2024-01-01T12:00:00Z",
      "authProvider": "google"
    },
    {
      "sessionId": "session-456",
      "createdAt": "2024-01-01T10:15:00Z",
      "lastAccessedAt": "2024-01-01T11:45:00Z",
      "expiresAt": "2024-01-01T12:15:00Z",
      "authProvider": "keycloak"
    }
  ]
}
```

### 6. 세션 통계

```http
GET /sessions/stats
```

**응답**:
```json
{
  "activeSessionCount": 1250,
  "timestamp": 1704110400000
}
```

### 7. 만료된 세션 정리

```http
POST /sessions/cleanup
```

**응답**:
```json
{
  "status": "completed",
  "cleanedSessionCount": 15,
  "timestamp": 1704110400000
}
```

## 마이크로서비스 통합

### 1. UserSessionClient 사용법

**의존성 주입**:
```java
@Service
@RequiredArgsConstructor
public class MyService {
    private final UserSessionClient userSessionClient;
    
    public Mono<String> processRequest(ServerHttpRequest request) {
        String sessionId = userSessionClient.extractSessionId(request);
        
        return userSessionClient.getCurrentUserContext(sessionId)
            .map(userContext -> {
                // 사용자 정보 활용
                String userId = userContext.getUserId();
                String email = userContext.getEmail();
                List<String> roles = userContext.getRoles();
                
                return "Processing for user: " + userId;
            });
    }
}
```

### 2. HTTP 기반 세션 검증

Redis 연결이 없는 마이크로서비스에서는 HTTP API 사용:

```java
@Service
public class HttpBasedSessionService {
    private final WebClient webClient;
    
    public Mono<UserSessionValidationResult> validateSession(String sessionId) {
        return webClient.post()
            .uri("http://gateway:8080/session/validate")
            .bodyValue(Map.of("sessionId", sessionId))
            .retrieve()
            .bodyToMono(Map.class)
            .map(this::parseValidationResult);
    }
}
```

### 3. 세션 ID 추출

요청에서 세션 ID를 추출하는 방법:

1. **X-Session-ID 헤더**:
   ```
   X-Session-ID: your-session-id
   ```

2. **Authorization 헤더**:
   ```
   Authorization: Session your-session-id
   ```

3. **Cookie**:
   ```
   Cookie: SESSION_ID=your-session-id; other=value
   ```

## 테스트 방법

### 1. 단위 테스트 실행

```bash
# 세션 서비스 테스트
./gradlew test --tests UserSessionServiceTest

# 세션 클라이언트 테스트
./gradlew test --tests UserSessionClientTest
```

### 2. 통합 테스트 실행

```bash
# Redis 컨테이너를 사용한 통합 테스트
./gradlew test --tests SessionManagementIntegrationTest
```

### 3. 수동 테스트

**1단계: OAuth2 로그인 후 세션 생성**
```bash
# 브라우저에서 로그인
open http://localhost:8080/oauth2/authorization/google

# 로그인 후 사용자 정보 확인
curl -X GET "http://localhost:8080/user" \
     -H "Cookie: SESSION_ID=your-session-id"
```

**2단계: 세션 검증**
```bash
curl -X POST "http://localhost:8080/session/validate" \
     -H "Content-Type: application/json" \
     -d '{"sessionId":"your-session-id"}'
```

**3단계: 세션 갱신**
```bash
curl -X POST "http://localhost:8080/session/your-session-id/refresh"
```

**4단계: 세션 무효화**
```bash
curl -X DELETE "http://localhost:8080/session/your-session-id"
```

## 성능 고려사항

### Redis 연결 풀 설정
- **max-active**: 최대 활성 연결 수 (기본: 8)
- **max-idle**: 최대 유휴 연결 수 (기본: 8)
- **timeout**: 연결 타임아웃 (기본: 2초)

### 세션 정리 작업
- **cleanup-interval**: 정리 작업 주기 (기본: 5분)
- **session-timeout**: 세션 만료시간 (기본: 1시간)

### 모니터링 지표
- 활성 세션 수: `/sessions/stats`
- Redis 연결 상태: `/actuator/health`
- 메트릭스: `/actuator/metrics`

## 보안 고려사항

1. **세션 ID 보안**
   - UUID v4 사용으로 예측 불가능한 세션 ID 생성
   - HTTPS 환경에서만 운영 권장

2. **Redis 보안**
   - Redis 패스워드 설정 필수
   - 네트워크 격리 및 방화벽 설정

3. **세션 데이터**
   - 민감한 정보는 세션에 저장하지 않음
   - 필요시 추가 암호화 적용 고려

## 트러블슈팅

### 1. Redis 연결 실패
```
org.springframework.data.redis.RedisConnectionFailureException
```
- Redis 서버 상태 확인
- 네트워크 연결 확인
- 패스워드 및 포트 설정 확인

### 2. 세션 만료
```json
{"valid": false, "error": "Invalid or expired session"}
```
- 세션 만료시간 확인 (`SESSION_TIMEOUT`)
- 마지막 접근 시간과 현재 시간 비교
- 정리 작업이 조기 실행되었는지 확인

### 3. 메모리 사용량 증가
- 만료된 세션 정리: `POST /sessions/cleanup`
- Redis 메모리 사용량 모니터링
- TTL 설정 확인

## 추가 리소스

- [Spring Session Redis 문서](https://docs.spring.io/spring-session/reference/guides/boot-redis.html)
- [Spring Cloud Gateway 필터](https://docs.spring.io/spring-cloud-gateway/docs/current/reference/html/)
- [Redis 성능 튜닝](https://redis.io/docs/management/optimization/)