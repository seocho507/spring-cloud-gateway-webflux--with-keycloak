# 환경 변수 설정 가이드

## 🎯 개요

이 가이드는 Spring Boot MSA Gateway 프로젝트에 필요한 모든 환경 변수 설정을 안내합니다.

## 📁 파일 구조

```
springboot-msa/
├── .env                # 실제 환경 변수 (Git에서 제외)
├── .env.example        # 환경 변수 템플릿
└── ENV_SETUP_GUIDE.md  # 이 가이드 문서
```

## 🚀 빠른 설정

### 1. 환경 변수 파일 복사
```bash
# Windows
copy .env.example .env

# Linux/Mac
cp .env.example .env
```

### 2. 필수 값 설정

`.env` 파일을 열어서 다음 **CHANGE_ME_*** 플레이스홀더 값들을 실제 값으로 변경:

```bash
# 🔐 보안 강화: 하드코딩된 비밀번호 제거됨
KEYCLOAK_CLIENT_SECRET=CHANGE_ME_TO_ACTUAL_SECRET
REDIS_PASSWORD=CHANGE_ME_TO_SECURE_PASSWORD
POSTGRES_PASSWORD=CHANGE_ME_TO_SECURE_PASSWORD
KEYCLOAK_ADMIN_PASSWORD=CHANGE_ME_TO_SECURE_ADMIN_PASSWORD

# Google OAuth2 설정
GOOGLE_CLIENT_ID=CHANGE_ME_TO_GOOGLE_CLIENT_ID
GOOGLE_CLIENT_SECRET=CHANGE_ME_TO_GOOGLE_CLIENT_SECRET
```

⚠️ **중요**: 모든 `CHANGE_ME_*` 값을 실제 보안 값으로 변경해야 합니다!

## 📋 환경 변수 상세 설명

### 🔐 **인증 관련 (필수)**

| 변수명 | 설명 | 보안 상태 | 설정 방법 |
|--------|------|-----------|-----------|
| `KEYCLOAK_CLIENT_SECRET` | Gateway 클라이언트 시크릿 | ✅ 환경변수로 분리 | Keycloak 관리 콘솔에서 복사 |
| `GOOGLE_CLIENT_SECRET` | Google OAuth2 클라이언트 시크릿 | ✅ 환경변수로 분리 | Google Cloud Console에서 복사 |
| `GOOGLE_CLIENT_ID` | Google OAuth2 클라이언트 ID | ✅ 환경변수로 분리 | Google Cloud Console에서 복사 |
| `KEYCLOAK_CLIENT_ID` | Keycloak 클라이언트 ID | ✅ 환경변수로 분리 | 기본값: `gateway-client` |

### 🏗️ **인프라 관련 (모두 환경변수 필수)**

| 변수명 | 보안 개선 | 설명 |
|--------|-----------|------|
| `REDIS_PASSWORD` | 🔒 **하드코딩 제거됨** | Redis 접속 비밀번호 - 안전한 값으로 설정 필요 |
| `POSTGRES_PASSWORD` | 🔒 **하드코딩 제거됨** | PostgreSQL 비밀번호 - 안전한 값으로 설정 필요 |
| `KEYCLOAK_ADMIN_PASSWORD` | 🔒 **새로 추가됨** | Keycloak 관리자 비밀번호 - 안전한 값으로 설정 필요 |
| `SPRING_PROFILES_ACTIVE` | ✅ 기본값 사용 가능 | Spring Boot 프로필 (`local`) |
| `SERVER_PORT` | ✅ 기본값 사용 가능 | Gateway 서버 포트 (`8080`) |

### 📊 **모니터링 관련 (선택사항)**

| 변수명 | 기본값 | 설명 |
|--------|--------|------|
| `LOGGING_LEVEL_GATEWAY` | `DEBUG` | Gateway 로그 레벨 |
| `MANAGEMENT_ENDPOINTS_WEB_EXPOSURE_INCLUDE` | `health,info,metrics...` | 노출할 관리 엔드포인트 |

## 🔧 단계별 설정 가이드

### Step 1: Keycloak Client Secret 획득

1. **Keycloak 관리 콘솔 접속**
   ```
   URL: http://localhost:8090
   Username: admin
   Password: admin123
   ```

2. **Realm 확인/생성**
   - 상단 드롭다운에서 `msa-realm` 선택
   - 없으면 "Create Realm" → Realm name: `msa-realm`

3. **Client 생성**
   - **Clients** → **Create client**
   - Client ID: `gateway-client`
   - Client type: `OpenID Connect`
   - Client authentication: `ON`

4. **Client Secret 복사**
   - **Clients** → `gateway-client` → **Credentials** 탭
   - Client Secret 값을 복사하여 `.env`의 `KEYCLOAK_CLIENT_SECRET`에 설정

### Step 2: Google Client Secret 획득

1. **Google Cloud Console 접속**
   - URL: https://console.cloud.google.com/
   - Google 계정으로 로그인

2. **OAuth2 클라이언트 찾기**
   - **API 및 서비스** → **사용자 인증 정보**
   - Client ID: `your-google-client-id.apps.googleusercontent.com` 찾기

3. **Client Secret 복사**
   - 해당 클라이언트 편집
   - Client Secret 값을 복사하여 `.env`의 `GOOGLE_CLIENT_SECRET`에 설정

4. **Redirect URI 추가** (중요)
   ```
   승인된 리디렉션 URI에 추가:
   http://localhost:8080/login/oauth2/code/google
   http://localhost:8090/realms/msa-realm/broker/google/endpoint
   ```

## ✅ 설정 확인

### 환경 변수 로드 테스트
```bash
# Docker Compose로 환경 변수 확인
docker-compose -f docker-compose-local.yml config

# 특정 서비스의 환경 변수 확인
docker-compose -f docker-compose-local.yml exec gateway env | grep -E "(KEYCLOAK|GOOGLE)"
```

### 서비스 시작 테스트
```bash
# 모든 서비스 시작
docker-compose -f docker-compose-local.yml up -d

# Gateway 로그 확인
docker-compose -f docker-compose-local.yml logs -f gateway

# 로그인 정보 API 테스트
curl http://localhost:8080/login-info
```

## 🚨 보안 주의사항

### 1. 보안 개선 완료 ✅
- ✅ **하드코딩된 비밀번호 완전 제거됨**
- ✅ **모든 secrets 환경변수로 분리됨**
- ✅ **Docker Compose env_file 설정 적용됨**
- ✅ **YAML 파일에서 민감 정보 제거됨**

### 2. .env 파일 보안
- ✅ `.env` 파일은 `.gitignore`에 포함됨 (버전 관리 제외)
- ✅ `.env.example`만 Git에 커밋됨 (CHANGE_ME_* 플레이스홀더)
- ❌ 실제 시크릿 값을 코드에 하드코딩 금지

### 3. 운영 환경 보안
```bash
# 운영 환경에서는 환경 변수로 직접 설정 권장
export KEYCLOAK_CLIENT_SECRET="actual-production-secret"
export REDIS_PASSWORD="secure-redis-password"
export POSTGRES_PASSWORD="secure-db-password"
export GOOGLE_CLIENT_SECRET="actual-google-secret"

# 또는 외부 비밀 관리 시스템 사용
# - AWS Secrets Manager
# - Azure Key Vault  
# - HashiCorp Vault
# - Kubernetes Secrets
```

### 3. 권한 설정
```bash
# .env 파일 권한 제한 (Linux/Mac)
chmod 600 .env

# 소유자만 읽기/쓰기 가능
ls -la .env
# -rw------- 1 user user 1234 Sep  1 10:24 .env
```

## 📚 추가 참고 자료

- **Keycloak 설정**: [`keycloak/README.md`](./keycloak/README.md)
- **Google OAuth2**: [`GOOGLE_SOCIAL_LOGIN_SETUP.md`](./GOOGLE_SOCIAL_LOGIN_SETUP.md)
- **Docker 설정**: [`README-LOCAL.md`](./README-LOCAL.md)
- **프로젝트 개요**: [`README.md`](./README.md)

---
📅 **최종 업데이트**: 2025-09-01  
🔒 **보안 강화 완료**: 모든 하드코딩된 비밀번호 환경변수로 분리  
✅ **보안 개선 사항**:
- Keycloak client secret 하드코딩 제거 
- Redis/PostgreSQL 패스워드 환경변수 분리
- Docker Compose env_file 설정 적용
- YAML 설정 파일 민감정보 제거

🔧 **다음 단계**: .env 파일에서 CHANGE_ME_* 값들을 실제 보안 값으로 변경