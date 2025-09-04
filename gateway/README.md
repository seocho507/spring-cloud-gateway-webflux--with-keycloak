# Spring Cloud Gateway

Spring Boot 3.5.5 기반의 Reactive API Gateway 서비스입니다.

## 🏗️ 아키텍처

- **Spring Cloud Gateway**: Reactive 기반 API 라우팅
- **OAuth2/OIDC**: Keycloak 통합 인증
- **Circuit Breaker**: Resilience4j 장애 대응
- **Session Management**: Redis 기반 세션 관리

## 📁 프로젝트 구조

```
gateway/
├── src/main/java/com/seocho507/gateway/
│   ├── GatewayApplication.java           # 메인 애플리케이션
│   ├── config/
│   │   └── KeycloakSecurityConfig.java   # OAuth2 보안 설정
│   └── controller/
│       └── AuthController.java           # 인증 API 컨트롤러
├── src/main/resources/
│   ├── application.yaml                  # 메인 설정
│   ├── application-local.yaml            # 로컬 환경 설정
│   └── application-docker.yaml           # Docker 환경 설정
└── docs/                                 # 문서
    ├── YAML_CONFIGURATION_GUIDE.md       # YAML 설정 가이드
    └── ESSENTIAL_YAML_CONFIG.md           # 필수 설정 가이드
```

## 🚀 빠른 시작

### 로컬 개발 환경
```bash
# 의존성 서비스 시작 (Keycloak, Redis, PostgreSQL)
docker-compose -f ../docker-compose-local.yml up -d keycloak-db keycloak redis

# Gateway 시작
./gradlew bootRun --args='--spring.profiles.active=local'
```

### Docker 환경
```bash
# 전체 서비스 시작
docker-compose -f ../docker-compose-local.yml up -d gateway
```

## 🔧 주요 설정

### OAuth2 인증 설정
- **Keycloak OIDC**: 메인 인증 방식
- **Google OAuth2**: 직접 소셜 로그인
- **JWT Resource Server**: 토큰 기반 API 접근

### API 라우팅
- `/api/users/**` → User Service (8081)
- `/api/payments/**` → Payment Service (8082)

## 📋 주요 엔드포인트

### 인증 관련
- `GET /login` - 로그인 페이지
- `GET /oauth2/authorization/keycloak` - Keycloak 로그인
- `GET /oauth2/authorization/google` - Google 로그인
- `POST /logout` - 로그아웃

### 사용자 정보
- `GET /user` - 사용자 프로필
- `GET /token-info` - JWT 토큰 정보
- `GET /login-info` - 로그인 옵션 정보

### 모니터링
- `GET /actuator/health` - 헬스체크
- `GET /actuator/prometheus` - 메트릭

## 📚 관련 문서

- [YAML 설정 가이드](./docs/YAML_CONFIGURATION_GUIDE.md)
- [필수 설정 가이드](./docs/ESSENTIAL_YAML_CONFIG.md)
- [프로젝트 전체 개요](../README.md)

---
📅 **업데이트**: 2025-09-01  
✅ **상태**: 통합 테스트 완료, 운영 준비