# 🚀 MSA Gateway 스크립트 가이드

Spring Boot MSA Gateway 프로젝트의 운영 및 관리 스크립트 모음입니다.

## 📁 스크립트 구조

```
scripts/
├── README.md                   # 📋 이 파일 - 스크립트 사용법
├── local-test.sh              # 🧪 로컬 통합 테스트 및 환경 시작 (Linux/macOS)
├── local-test.bat             # 🧪 로컬 통합 테스트 및 환경 시작 (Windows)
├── local-stop.sh              # 🛑 로컬 환경 안전 중지 (Linux/macOS)
├── local-stop.bat             # 🛑 로컬 환경 안전 중지 (Windows)
└── test-admin-api.sh          # ⚙️ Admin API 기능 테스트
```

## 🎯 스크립트별 상세 설명

### 🧪 local-test.sh/.bat (플랫폼별 시스템 시작)
**목적**: 로컬 개발 환경의 전체 시스템 시작 및 통합 테스트

**주요 기능**:
- ✅ Docker 및 환경 변수 검증
- 🏗️ Gateway 이미지 빌드
- 🚀 인프라 서비스 순차 시작 (PostgreSQL, Redis, Keycloak)
- 🚪 Gateway 및 Nginx 시작
- 🧪 통합 테스트 자동 실행 (7개 핵심 테스트)
- 📊 접속 정보 및 다음 단계 안내

**포함된 서비스**:
- **Gateway** (8080) - Spring Cloud Gateway + Admin API
- **Keycloak** (8090) - OAuth2/OIDC 인증 서버 
- **PostgreSQL** (5432) - Keycloak 데이터베이스
- **Redis** (6379) - 세션 관리 및 캐시
- **Nginx** (80) - 리버스 프록시

**사용법**:
```bash
# Linux/macOS
./scripts/local-test.sh

# Windows
.\scripts\local-test.bat
```

### 🛑 local-stop.sh/.bat (플랫폼별 시스템 중지)
**목적**: 로컬 환경의 안전한 서비스 중지 및 리소스 정리

**주요 기능**:
- 🛑 모든 컨테이너 안전 중지
- 💽 데이터 볼륨 제거 옵션 (선택사항)
- 🧹 Docker 리소스 정리 옵션 (선택사항)
- 📋 정리 결과 리포트

**사용법**:
```bash
# Linux/macOS
./scripts/local-stop.sh

# Windows  
.\scripts\local-stop.bat

# 대화형으로 다음 옵션들을 선택할 수 있습니다:
# - 데이터 볼륨 제거 (y/N)
# - 미사용 Docker 리소스 정리 (y/N)
```

### ⚙️ test-admin-api.sh
**목적**: Admin API의 모든 기능을 체계적으로 테스트

**테스트 범위**:
- 🔍 Admin API 헬스체크
- 📊 세션 관리 기능 (개수 조회, 목록, 정리, 삭제)
- 🔴 Redis 관리 기능 (키 조회, 상태 확인)
- 🌐 Nginx 프록시를 통한 접근
- ⚡ 동시 요청 처리 성능
- 🛡️ 에러 핸들링

**사용법**:
```bash
# 기본 시스템이 실행 중인 상태에서
./scripts/test-admin-api.sh
```

## 🚀 빠른 시작 가이드

### 1단계: 환경 준비
```bash
# .env 파일이 없다면 생성
cp .env.example .env

# Docker 실행 확인
docker --version
docker-compose --version
```

### 2단계: 시스템 시작
```bash
# 전체 시스템 시작 + 자동 테스트
# Linux/macOS
./scripts/local-test.sh

# Windows
.\scripts\local-test.bat
```

### 3단계: 접속 확인
스크립트 성공 시 다음 URL들이 제공됩니다:
- **메인**: http://localhost (Nginx 프록시)
- **Gateway**: http://localhost:8080
- **Admin API**: http://localhost:8080/admin/health
- **Keycloak**: http://localhost:8090 (admin/admin123)

### 4단계: Admin API 테스트
```bash
```

### 5단계: 시스템 중지
```bash
# Linux/macOS
./scripts/local-stop.sh

# Windows
.\scripts\local-stop.bat
```

## 📋 통합 테스트 항목

`local-test.sh`가 자동으로 실행하는 7개 핵심 테스트:

| 테스트 | 엔드포인트 | 검증 내용 |
|--------|------------|-----------|
| Nginx 헬스체크 | `http://localhost/nginx-health` | 프록시 서버 상태 |
| Gateway 헬스체크 (Nginx via) | `http://localhost/actuator/health` | 프록시를 통한 게이트웨이 접근 |
| Gateway 헬스체크 (Direct) | `http://localhost:8080/actuator/health` | 직접 게이트웨이 접근 |
| 로그인 페이지 | `http://localhost/login` | OAuth2 로그인 페이지 |
| Google OAuth2 | `http://localhost/oauth2/authorization/google` | 소셜 로그인 리다이렉션 |
| Keycloak Realm (Direct) | `http://localhost:8090/realms/msa-realm` | 인증 서버 직접 접근 |
| Keycloak Realm (via Nginx) | `http://localhost/realms/msa-realm` | 프록시를 통한 인증 서버 |

## 🔧 문제 해결 가이드

### 🐳 Docker 관련 문제

#### Docker가 실행되지 않음
```bash
# Windows
# Docker Desktop 시작 확인

# Linux
sudo systemctl start docker
sudo systemctl enable docker

# 상태 확인
docker info
```

#### 포트 충돌 (8080, 8090, 80 등)
```bash
# 포트 사용 확인
netstat -tulpn | grep :8080

# Windows에서
netstat -ano | findstr :8080

# 충돌하는 프로세스 종료 후 재시도
```

### 📁 환경 설정 문제

#### .env 파일 설정 확인
```bash
# .env 파일 존재 여부
ls -la .env

# 주요 환경변수 확인
grep -E "GOOGLE_CLIENT|KEYCLOAK_CLIENT" .env

# 필수 환경변수 누락시
cp .env.example .env
```

#### OAuth2 클라이언트 설정 문제
```bash
# Google Client ID/Secret 확인
echo $GOOGLE_CLIENT_ID
echo $GOOGLE_CLIENT_SECRET

# Keycloak Client Secret 확인  
echo $KEYCLOAK_CLIENT_SECRET
```

### 🚪 서비스 시작 문제

#### 개별 서비스 로그 확인
```bash
# Gateway 로그
docker-compose -f docker-compose-local.yml logs gateway

# Keycloak 로그
docker-compose -f docker-compose-local.yml logs keycloak

# 모든 서비스 로그
docker-compose -f docker-compose-local.yml logs
```

#### 서비스 상태 확인
```bash
# 컨테이너 상태
docker-compose -f docker-compose-local.yml ps

# 헬스체크 상태
curl http://localhost:8080/actuator/health
curl http://localhost:8090/realms/msa-realm
```

#### 개별 서비스 재시작
```bash
# Gateway만 재시작
docker-compose -f docker-compose-local.yml restart gateway

# Keycloak만 재시작  
docker-compose -f docker-compose-local.yml restart keycloak
```

### 🔧 메모리/리소스 문제

#### 메모리 부족
```bash
# Docker 메모리 사용량 확인
docker stats

# 최소 4GB RAM 권장
# Docker Desktop 설정에서 메모리 증가
```

#### 디스크 공간 부족
```bash
# Docker 디스크 사용량
docker system df

# 정리
docker system prune -f
docker volume prune -f
```

## 📊 성능 및 모니터링

### 📈 메트릭 확인
```bash
# Prometheus 메트릭
curl http://localhost:8080/actuator/prometheus

# Gateway 라우팅 정보
curl http://localhost:8080/actuator/gateway/routes

# 세션 관리 상태
curl http://localhost:8080/admin/sessions/count
```

### 📋 Admin API 활용
```bash
# 시스템 상태 확인
curl http://localhost:8080/admin/health

# 활성 세션 모니터링
curl http://localhost:8080/admin/sessions/list

# Redis 키 조회
curl "http://localhost:8080/admin/redis/keys?pattern=spring:session:*"

# 만료 세션 정리
curl -X POST http://localhost:8080/admin/sessions/cleanup
```

## 📚 관련 문서

### 🏗️ 아키텍처
- [프로젝트 메인 README](../README.md) - 전체 시스템 개요
- [Gateway 설정 가이드](../gateway/README.md) - API Gateway 상세 설정

### 🔐 보안 설정  
- [환경 변수 가이드](../docs/ENV_SETUP_GUIDE.md) - .env 파일 설정
- [Keycloak 설정](../keycloak/README.md) - 인증 서버 설정

### ⚙️ 관리 및 모니터링
- [Admin API 가이드](../docs/ADMIN_API_GUIDE.md) - 관리 API 사용법
- [세션 관리 가이드](../docs/SESSION_MANAGEMENT_GUIDE.md) - 세션 관리 시스템

### 🧪 테스트
- [세션 테스팅 가이드](../docs/SESSION_TESTING_GUIDE.md) - 세션 기능 테스트

## ✅ 스크립트 개선사항 (2025-09-01)

### 이전 대비 개선점
- 🧪 **통합 테스트 기반**: 실제 검증된 구성으로 시스템 시작
- 🎯 **목적별 명확화**: 각 스크립트의 역할과 사용법 명확히 정리
- 🔍 **자동 검증**: 7개 핵심 기능 자동 테스트
- 📊 **상세 피드백**: 각 단계별 성공/실패 상태 시각적 표시  
- 🛡️ **안전한 중지**: 데이터 보존 옵션과 함께 안전한 환경 정리
- ⚙️ **Admin API 테스트**: 새로 추가된 관리 API 전용 테스트 스크립트
- 💡 **문제 해결 지원**: 일반적인 문제 상황과 해결 방법 제시

### 제거된 스크립트
- `production-deploy.sh` - 현재 개발 환경에서 불필요
- `production-stop.sh` - 현재 개발 환경에서 불필요  
- 기타 legacy 스크립트들 - 최신 구성으로 통합

---

📅 **최종 업데이트**: 2025-09-01  
✅ **테스트 기반**: 7개 통합 테스트 100% 통과 구성  
🎯 **목표**: 개발자 친화적이고 안정적인 환경 관리