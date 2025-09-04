# 필수 YAML 설정 가이드
## Spring Boot MSA Gateway - 현재 프로젝트 핵심 설정

> **🎯 현재 상태**: Spring Boot 3.5.5 + Keycloak OAuth2 + Redis Session 기반  
> **📋 전체 가이드**: [`YAML_CONFIGURATION_GUIDE.md`](./YAML_CONFIGURATION_GUIDE.md) 참고  
> **🏠 Gateway 홈**: [`../README.md`](../README.md) - Gateway 서비스 개요

## 📋 현재 적용된 핵심 설정

### ✅ **완료된 구성 요소**
- Spring Boot 3.5.5 (Reactive Gateway)  
- Keycloak OAuth2/OIDC 인증
- Redis 세션 관리
- Resilience4j Circuit Breaker
- Prometheus 메트릭
- Docker Compose 환경

### 🔧 **설정 파일 구조**
```
gateway/src/main/resources/
├── application.yaml        # ✅ 메인 설정 (Spring Cloud Gateway 2025.0.0)
├── application-local.yaml  # ✅ 로컬 환경 (현재 적용중) 
└── application-docker.yaml # ✅ Docker 환경 (준비됨)
```

## 🔧 핵심 설정 섹션

### 1. **Application 기본 설정**
```yaml
# 현재 적용된 설정
spring:
  application:
    name: api-gateway
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:local}
  main:
    web-application-type: reactive
    banner-mode: console
  lifecycle:
    timeout-per-shutdown-phase: 30s

server:
  port: ${SERVER_PORT:8080}
  shutdown: graceful
  netty:
    connection-timeout: 2s
    idle-timeout: 15s
```

### 2. **Keycloak OAuth2 인증** (핵심)
```yaml
# 현재 적용된 Keycloak 설정
spring:
  security:
    oauth2:
      client:
        provider:
          keycloak:
            issuer-uri: ${KEYCLOAK_ISSUER_URI:http://localhost:8090/realms/msa-realm}
            user-name-attribute: preferred_username
        registration:
          keycloak:
            provider: keycloak
            client-id: ${KEYCLOAK_CLIENT_ID:gateway-client}
            client-secret: ${KEYCLOAK_CLIENT_SECRET:your-keycloak-client-secret}
            authorization-grant-type: authorization_code
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"
            scope: [openid, profile, email]
            client-name: Keycloak
      resourceserver:
        jwt:
          issuer-uri: ${KEYCLOAK_ISSUER_URI:http://localhost:8090/realms/msa-realm}
          jwk-set-uri: ${KEYCLOAK_ISSUER_URI:http://localhost:8090/realms/msa-realm}/protocol/openid-connect/certs
```

### 3. **Redis 세션 관리**
```yaml
# 현재 적용된 Redis 설정
spring:
  data:
    redis:
      host: ${SPRING_DATA_REDIS_HOST:localhost}
      port: ${SPRING_DATA_REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:redis123}
      timeout: 2000ms
      lettuce:
        pool:
          max-active: 8
          max-idle: 8
  session:
    store-type: redis
    timeout: 30m
```

### 4. **Gateway 라우팅 설정**
```yaml
# 현재 적용된 Gateway 설정
spring:
  cloud:
    gateway:
      # 글로벌 CORS
      globalcors:
        cors-configurations:
          '[/**]':
            allowedOriginPatterns: "*"
            allowedMethods: [GET, POST, PUT, DELETE, OPTIONS]
            allowedHeaders: "*"
            allowCredentials: true
            maxAge: 3600
      
      # 보안 및 재시도 기본 필터
      default-filters:
        - name: SecureHeaders
          args:
            frame-options: DENY
            content-type-options: nosniff
            referrer-policy: strict-origin-when-cross-origin
        - name: Retry
          args:
            retries: 3
            statuses: BAD_GATEWAY,SERVICE_UNAVAILABLE
            methods: GET,POST
      
      # 마이크로서비스 라우트
      routes:
        - id: user-service
          uri: http://user-service:80
          predicates:
            - Path=/api/users/**
          filters:
            - name: RewritePath
              args:
                regexp: /api/users/(?<segment>.*)
                replacement: /${segment}
            - name: CircuitBreaker
              args:
                name: user-service
                fallbackUri: forward:/fallback/users
        
        - id: payment-service
          uri: http://payment-service:80
          predicates:
            - Path=/api/payments/**
          filters:
            - name: RewritePath
              args:
                regexp: /api/payments/(?<segment>.*)
                replacement: /${segment}
            - name: CircuitBreaker
              args:
                name: payment-service
                fallbackUri: forward:/fallback/payments
```

### 5. **Resilience4j Circuit Breaker**
```yaml
# 현재 적용된 Circuit Breaker 설정
resilience4j:
  circuitbreaker:
    configs:
      default:
        sliding-window-size: 10
        minimum-number-of-calls: 5
        failure-rate-threshold: 50
        wait-duration-in-open-state: 10s
        permitted-number-of-calls-in-half-open-state: 3
        register-health-indicator: true
    instances:
      user-service:
        base-config: default
        failure-rate-threshold: 60
      payment-service:
        base-config: default
        failure-rate-threshold: 40
      actuator:
        failure-rate-threshold: 70
        sliding-window-size: 5

  retry:
    configs:
      default:
        max-attempts: 3
        wait-duration: 500ms
    instances:
      user-service:
        max-attempts: 4
        wait-duration: 1s

  ratelimiter:
    configs:
      default:
        limit-for-period: 50
        limit-refresh-period: 1s
        timeout-duration: 1s
    instances:
      user-service:
        limit-for-period: 100
      payment-service:
        limit-for-period: 20
```

### 6. **모니터링 & Health Check**
```yaml
# 현재 적용된 모니터링 설정
management:
  endpoints:
    web:
      exposure:
        include: health,info,metrics,prometheus,gateway
      base-path: /actuator
  endpoint:
    health:
      show-details: when-authorized
      probes:
        enabled: true
      group:
        readiness:
          include: readinessState,redis
        liveness:
          include: livenessState
    prometheus:
      enabled: true
  metrics:
    tags:
      application: ${spring.application.name}
      environment: ${spring.profiles.active}
    export:
      prometheus:
        enabled: true
```

## 🌍 환경별 차이점

### Local Profile (`application-local.yaml`)
```yaml
spring:
  config:
    activate:
      on-profile: local
  
  # 로컬 Keycloak 연결
  security:
    oauth2:
      client:
        provider:
          keycloak:
            issuer-uri: http://localhost:8090/realms/msa-realm

# 개발 디버깅 로그
logging:
  level:
    root: INFO
    org.springframework.cloud.gateway: DEBUG
    org.springframework.security: DEBUG
    org.springframework.web.reactive: DEBUG
```

### Docker Profile (`application-docker.yaml`)
```yaml
spring:
  config:
    activate:
      on-profile: docker
  
  # Docker 내부 통신
  security:
    oauth2:
      client:
        provider:
          keycloak:
            issuer-uri: http://keycloak:8080/realms/msa-realm

# Production 수준 로그
logging:
  level:
    root: INFO
    org.springframework.cloud.gateway: INFO
```

## 🔑 필수 환경 변수

| 환경 변수 | 기본값 | 필수여부 | 설명 |
|-----------|--------|----------|------|
| `SPRING_PROFILES_ACTIVE` | `local` | 🟡 권장 | 활성 프로필 |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8090/realms/msa-realm` | 🟡 권장 | Keycloak Realm URI |
| `KEYCLOAK_CLIENT_ID` | `gateway-client` | 🟡 권장 | OAuth2 클라이언트 ID |
| `KEYCLOAK_CLIENT_SECRET` | - | 🔴 필수 | OAuth2 클라이언트 시크릿 |
| `REDIS_PASSWORD` | `redis123` | 🟡 권장 | Redis 비밀번호 |
| `SERVER_PORT` | `8080` | 🟢 선택 | 서버 포트 |

## ⚙️ 현재 설정 상태 요약

### ✅ **완전 설정됨**
- Spring Boot & Gateway 기본 구성
- Keycloak OAuth2 클라이언트 설정
- Redis 세션 관리
- Circuit Breaker & 복원력 패턴
- 모니터링 & 헬스체크

### 🟡 **설정 필요** (사용자 작업)
- Keycloak Realm 생성 (`msa-realm`)
- Gateway Client 생성 (`gateway-client`) 
- Client Secret 환경변수 설정
- 소셜 로그인 Provider 연동 (선택)

### 🔄 **준비됨**
- Docker 환경 전환 (profile 변경만 필요)
- Production 환경 배포

## 📚 추가 참고 문서

- **Keycloak 설정**: [`/keycloak/README.md`](../../../keycloak/README.md)
- **소셜 로그인**: [`/KEYCLOAK_SOCIAL_LOGIN_SETUP.md`](../../../KEYCLOAK_SOCIAL_LOGIN_SETUP.md)
- **전체 가이드**: [`YAML_CONFIGURATION_GUIDE.md`](./YAML_CONFIGURATION_GUIDE.md)
- **프로젝트 개요**: [`/README.md`](../../../README.md)

---
📅 **최종 업데이트**: 2025-09-01  
🎯 **현재 완성도**: 85% (Keycloak 설정만 완료하면 즉시 사용 가능)