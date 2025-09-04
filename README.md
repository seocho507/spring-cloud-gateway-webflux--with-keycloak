# Spring Boot MSA Gateway with OAuth2 Social Login

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5.5-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Keycloak](https://img.shields.io/badge/Keycloak-26.0-blue.svg)](https://www.keycloak.org/)
[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.java.net/)
[![Docker](https://img.shields.io/badge/Docker-Compose-blue.svg)](https://docs.docker.com/compose/)

Spring Cloud Gateway를 중심으로 한 마이크로서비스 아키텍처와 Keycloak을 활용한 OAuth2 소셜 로그인 통합 시스템

## 🏗️ 시스템 아키텍처

```mermaid
graph TB
    User[👤 User/Client] --> Nginx[🌐 Nginx Reverse Proxy :80]
    Nginx --> Gateway[🚪 Spring Cloud Gateway :8080]
    
    Gateway --> Keycloak[🔐 Keycloak :8090]
    Gateway --> Redis[🔴 Redis :6379]
    Gateway --> Admin[⚙️ Admin API]
    
    Keycloak --> PostgreSQL[(🗄️ PostgreSQL :5432)]
    Gateway --> Prometheus[📊 Prometheus :9090]
    Prometheus --> Grafana[📈 Grafana :3000]
    
    subgraph "OAuth2 Providers"
        Google[🌐 Google OAuth2]
        GitHub[🐙 GitHub OAuth2] 
        Kakao[💬 Kakao OAuth2]
    end
    
    Keycloak --> Google
    Keycloak --> GitHub  
    Keycloak --> Kakao
    
    subgraph "Future Microservices"
        Service1[📦 Service 1]
        Service2[📦 Service 2]
        ServiceN[📦 Service N]
    end
    
    Gateway -.-> Service1
    Gateway -.-> Service2
    Gateway -.-> ServiceN
```

## ✨ 주요 기능

### 🚪 API Gateway
- **Spring Cloud Gateway** - WebFlux 기반 Reactive 게이트웨이
- **Circuit Breaker** - Resilience4j 기반 장애 복구
- **Rate Limiting** - Redis 기반 요청 속도 제한
- **CORS 지원** - 다양한 클라이언트 지원
- **SSL/TLS** - HTTPS 지원

### 🔐 인증 & 보안
- **Keycloak 중앙 집중식 인증 서버**
  - Google OAuth2 소셜 로그인
  - GitHub OAuth2 소셜 로그인
  - Kakao OAuth2 소셜 로그인 (준비됨)
- **JWT 토큰 기반 인증**
- **Session Management** - Redis 기반 세션 관리
- **Admin API** - 세션 모니터링 및 관리

### 📊 모니터링 & 운영
- **Health Checks** - 상태 모니터링
- **Metrics** - Prometheus 메트릭 수집
- **Distributed Tracing** - 요청 추적
- **Centralized Logging** - 통합 로깅

### 🐳 배포 & 환경
- **Docker Compose** - 로컬 개발 환경
- **Multi-Profile** - local, docker, production
- **Environment Configuration** - .env 기반 설정 관리

## 🚀 빠른 시작

### 필수 요구사항
- Java 17+
- Docker & Docker Compose
- 충분한 메모리 (최소 4GB)

### 1. 저장소 복제
```bash
git clone <repository-url>
cd springboot-msa
```

### 2. 환경 설정
```bash
# .env 파일 생성
cp .env.example .env

# OAuth2 클라이언트 설정 (필수)
# .env 파일에서 다음 값들을 실제 값으로 변경:
# KEYCLOAK_CLIENT_SECRET=your-keycloak-client-secret
# GOOGLE_CLIENT_ID=your-google-client-id
# GOOGLE_CLIENT_SECRET=your-google-client-secret
```

### 3. 시스템 시작
```bash
# 모든 서비스 시작 및 통합 테스트 실행
# Linux/macOS
./scripts/local-test.sh

# Windows
.\scripts\local-test.bat

# 또는 개별 시작
docker-compose -f docker-compose-local.yml up -d
```

### 4. 접속 확인
- **메인 프록시**: http://localhost (Nginx)
- **Gateway 직접**: http://localhost:8080
- **Keycloak 관리**: http://localhost:8090 (admin/admin123)
- **Admin API**: http://localhost:8080/admin/health

## 🔧 주요 엔드포인트

### 인증 관련
```bash
# 로그인 페이지
GET  http://localhost/login

# Google OAuth2 로그인
GET  http://localhost/oauth2/authorization/google

# Keycloak OAuth2 로그인  
GET  http://localhost/oauth2/authorization/keycloak

# 로그아웃
POST http://localhost/logout
```

### Admin API
```bash
# API 상태 확인
GET  http://localhost:8080/admin/health

# 활성 세션 수 조회
GET  http://localhost:8080/admin/sessions/count

# 활성 세션 목록
GET  http://localhost:8080/admin/sessions/list

# 만료된 세션 정리
POST http://localhost:8080/admin/sessions/cleanup

# Redis 키 조회
GET  http://localhost:8080/admin/redis/keys?pattern=spring:session:*
```

### 모니터링
```bash
# Health Check
GET  http://localhost:8080/actuator/health

# Metrics (Prometheus format)
GET  http://localhost:8080/actuator/prometheus

# Gateway Routes 정보
GET  http://localhost:8080/actuator/gateway/routes
```

## 📁 프로젝트 구조

```
springboot-msa/
├── .env                           # 환경 변수 설정
├── .env.example                   # 환경 변수 템플릿
├── docker-compose-local.yml       # 로컬 개발용 Docker Compose
├── gateway/                       # Spring Cloud Gateway
│   ├── src/main/java/
│   │   └── com/seocho507/gateway/
│   │       ├── controller/        # REST 컨트롤러
│   │       │   ├── AuthController.java
│   │       │   └── AdminController.java
│   │       ├── service/           # 비즈니스 서비스
│   │       │   └── UserSessionService.java
│   │       ├── config/            # 설정 클래스
│   │       │   ├── SecurityConfig.java
│   │       │   └── RedisConfig.java
│   │       └── domain/            # 도메인 모델
│   │           └── UserSession.java
│   └── src/main/resources/
│       ├── application.yaml       # 메인 설정
│       ├── application-local.yaml # 로컬 개발 설정
│       └── application-docker.yaml# Docker 환경 설정
├── keycloak/                      # Keycloak 설정
├── nginx/                         # Nginx 설정
├── prometheus/                    # Prometheus 설정
├── scripts/                       # 운영 스크립트 (크로스 플랫폼)
│   ├── local-test.sh             # 통합 테스트 (Linux/macOS)
│   ├── local-test.bat            # 통합 테스트 (Windows)
│   ├── local-stop.sh             # 서비스 중지 (Linux/macOS)
│   ├── local-stop.bat            # 서비스 중지 (Windows)
│   └── test-admin-api.sh         # Admin API 테스트
└── docs/                          # 문서
    ├── ADMIN_API_GUIDE.md        # Admin API 가이드
    ├── SESSION_MANAGEMENT_GUIDE.md
    └── SESSION_TESTING_GUIDE.md
```

## 🔗 OAuth2 설정 가이드

### Google OAuth2 설정
1. [Google Cloud Console](https://console.cloud.google.com) 접속
2. OAuth2 Client 생성 후 Redirect URI 추가:
   - `http://localhost:8080/login/oauth2/code/google`
   - `http://localhost/login/oauth2/code/google`
3. `.env` 파일에 Client ID/Secret 설정

### Keycloak 설정
1. Keycloak 관리 콘솔 접속: http://localhost:8090
2. `msa-realm` Realm에서 `gateway-client` Client 설정
3. Google Identity Provider 추가
4. Client Secret을 `.env` 파일에 설정

자세한 설정은 [Keycloak 설정 가이드](./keycloak/README.md)를 참조하세요.

## 📊 세션 관리

이 시스템은 Redis 기반의 분산 세션 관리를 제공합니다:

- **세션 저장소**: Redis
- **세션 만료**: 30분 (설정 가능)
- **자동 정리**: 5분 간격 (설정 가능)
- **관리 API**: Admin API를 통한 세션 모니터링

자세한 내용은 [세션 관리 가이드](./docs/SESSION_MANAGEMENT_GUIDE.md)를 참조하세요.

## 🧪 테스트

### 통합 테스트 실행
```bash
# 전체 시스템 테스트
# Linux/macOS
./scripts/local-test.sh
# Windows  
.\scripts\local-test.bat

# Admin API 테스트
./scripts/test-admin-api.sh
```

### 수동 테스트
```bash
# 세션 생성 (브라우저에서)
open http://localhost/login

# 세션 확인
curl http://localhost:8080/admin/sessions/count

# 세션 목록 조회  
curl http://localhost:8080/admin/sessions/list
```

## 📈 모니터링

### Prometheus 메트릭
- Gateway 요청 메트릭
- 세션 관련 메트릭
- Circuit Breaker 상태
- Redis 연결 상태

### Health Checks
- Liveness: `/actuator/health/liveness`
- Readiness: `/actuator/health/readiness`
- Components: Redis, Database 상태

## 🛠️ 운영

### 서비스 중지
```bash
# Linux/macOS
./scripts/local-stop.sh

# Windows
.\scripts\local-stop.bat
```

### 로그 확인
```bash
# Gateway 로그
docker-compose -f docker-compose-local.yml logs -f gateway

# 모든 서비스 로그
docker-compose -f docker-compose-local.yml logs -f
```

### 데이터 초기화
```bash
# 볼륨 포함 전체 정리
docker-compose -f docker-compose-local.yml down -v

# 이미지 재빌드
docker-compose -f docker-compose-local.yml build --no-cache
```

## 📚 문서 구조

### 🚀 **빠른 시작**
- [환경 변수 설정](docs/ENV_SETUP_GUIDE.md) - 필수 환경 설정
- [스크립트 가이드](scripts/README.md) - 테스트 및 배포 스크립트
- [통합 테스트 보고서](docs/INTEGRATION_TEST_REPORT.md) - 시스템 검증 결과

### 🔐 **인증 및 보안**  
- [Keycloak 설정](keycloak/README.md) - Identity Provider 구성
- [소셜 로그인 설정](keycloak/SOCIAL_LOGIN_SETUP.md) - OAuth2 통합
- [보안 감사 보고서](SECURITY_AUDIT_REPORT.md) - 보안 현황

### ⚙️ **서비스 구성**
- [Gateway 개요](gateway/README.md) - API Gateway 설정
- [필수 YAML 설정](gateway/docs/ESSENTIAL_YAML_CONFIG.md) - 핵심 구성
- [세션 관리 가이드](docs/SESSION_MANAGEMENT_GUIDE.md) - Redis 세션 관리
- [Admin API 가이드](docs/ADMIN_API_GUIDE.md) - 관리 API 사용법

### 🛠️ **개발 가이드**
- [개발 규칙](CLAUDE.md) - 코딩 컨벤션 및 아키텍처 가이드
- [브랜치 전략](BRANCH_STRATEGY.md) - Git 워크플로우  
- [로깅 전략](LOGGING_STRATEGY.md) - 로그 관리 및 최적화
- [Request Tracing](REQUEST_TRACING_GUIDE.md) - 요청 추적 시스템

## 🤝 기여하기

1. Fork the Project
2. Create your Feature Branch (`git checkout -b feature/AmazingFeature`)
3. Commit your Changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the Branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

## 📄 라이선스

이 프로젝트는 MIT 라이선스 하에 있습니다. 자세한 내용은 [LICENSE](LICENSE) 파일을 참조하세요.

## 📞 지원

문제가 있으시거나 질문이 있으시면:

1. [Issues](../../issues)를 확인해보세요
2. 새로운 Issue를 생성하세요
3. [Discussions](../../discussions)에 참여하세요

---

⭐ 이 프로젝트가 도움이 되셨다면 Star를 눌러주세요!

---

## 📋 환경 지원
- **운영체제**: Windows, Linux, macOS
- **아키텍처**: x86_64, ARM64 (Docker 기반)
- **스크립트**: 플랫폼별 최적화 (.sh, .bat)

**Updated**: 2025-09-02
**Consolidated**: 크로스 플랫폼 지원 및 문서 체계화 완료