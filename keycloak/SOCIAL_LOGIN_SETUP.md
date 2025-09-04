# Keycloak 소셜 로그인 설정 가이드

Keycloak을 사용하여 Google, GitHub, Kakao 등 다양한 소셜 로그인을 통합 관리하는 방법을 안내합니다.

> **🎯 현재 상태**: Keycloak 26.0, PostgreSQL 16 Docker 환경 구성 완료  
> **📋 빠른 설정**: [`keycloak/README.md`](./keycloak/README.md) 참고

## 📋 목차
1. [현재 환경 확인](#1-현재-환경-확인)
2. [Realm 생성 및 설정](#2-realm-생성-및-설정)
3. [Gateway 클라이언트 설정](#3-gateway-클라이언트-설정)
4. [Google 소셜 로그인 연동](#4-google-소셜-로그인-연동)
5. [GitHub 소셜 로그인 연동](#5-github-소셜-로그인-연동)
6. [Kakao 소셜 로그인 연동](#6-kakao-소셜-로그인-연동)
7. [Gateway 연동 테스트](#7-gateway-연동-테스트)

## 1. 현재 환경 확인

### 서비스 상태 확인
```bash
# 현재 실행중인 서비스 확인
docker-compose -f docker-compose-local.yml ps

# 필요시 Keycloak 관련 서비스 시작
docker-compose -f docker-compose-local.yml up -d keycloak-db keycloak redis
```

**✅ 현재 실행중인 서비스**:
- **Keycloak**: http://localhost:8090 (admin/admin123)
- **PostgreSQL**: localhost:5432 (keycloak/keycloak123)
- **Redis**: localhost:6379 (password: redis123)

### 관리자 콘솔 접속 확인
```bash
# Keycloak 접속 테스트
curl -I http://localhost:8090

# 결과: HTTP/1.1 302 Found (정상 - 관리 콘솔로 리디렉션)
```

**관리자 콘솔**: http://localhost:8090
- Username: `admin` 
- Password: `admin123`

## 2. Realm 생성 및 설정

### 새 Realm 생성
1. 왼쪽 상단 "Master" 드롭다운 클릭 → "Create Realm"
2. Realm 설정:
   ```
   Realm name: msa-realm
   Display name: MSA Gateway Realm
   Enabled: ON
   ```
3. "Create" 클릭

### Realm 기본 설정
1. **Realm Settings** → **General**:
   - User-Managed Access: ON
   - Endpoints: OpenID Endpoint Configuration 확인

2. **Realm Settings** → **Login**:
   - User registration: ON (사용자 자가 등록 허용)
   - Edit username: OFF
   - Forgot password: ON
   - Remember me: ON
   - Verify email: ON (권장)

3. **Realm Settings** → **Email**:
   ```
   From: noreply@yourdomain.com
   Host: smtp.gmail.com (Gmail 예시)
   Port: 587
   Enable StartTLS: ON
   Username: your-email@gmail.com
   Password: app-specific-password
   ```

## 3. Google 소셜 로그인 연동

### Google Cloud Console 설정
1. [Google Cloud Console](https://console.cloud.google.com) 접속
2. OAuth 2.0 클라이언트 ID 생성
3. 승인된 리디렉션 URI 추가:
   ```
   http://localhost:8090/realms/msa-realm/broker/google/endpoint
   ```

### Keycloak에 Google Identity Provider 추가
1. **Identity Providers** → "Add provider" → "Google"
2. 설정 입력:
   ```
   Alias: google
   Display Name: Google
   Client ID: [Google에서 발급받은 Client ID]
   Client Secret: [Google에서 발급받은 Client Secret]
   ```
3. Advanced Settings:
   - Store Tokens: ON
   - Trust Email: ON
   - First Login Flow: first broker login
4. "Save" 클릭

### Mapper 설정 (선택사항)
1. Identity Provider 목록에서 "google" 클릭
2. "Mappers" 탭 → "Add mapper"
3. 예시 매퍼:
   ```
   Name: email
   Mapper Type: Attribute Importer
   Claim: email
   User Attribute Name: email
   ```

## 4. GitHub 소셜 로그인 연동

### GitHub OAuth App 생성
1. GitHub → Settings → Developer settings → OAuth Apps
2. "New OAuth App" 클릭
3. 설정:
   ```
   Application name: MSA Gateway
   Homepage URL: http://localhost:8080
   Authorization callback URL: http://localhost:8090/realms/msa-realm/broker/github/endpoint
   ```

### Keycloak에 GitHub Identity Provider 추가
1. **Identity Providers** → "Add provider" → "GitHub"
2. 설정 입력:
   ```
   Alias: github
   Display Name: GitHub
   Client ID: [GitHub OAuth App의 Client ID]
   Client Secret: [GitHub OAuth App의 Client Secret]
   ```
3. "Save" 클릭

## 5. Kakao 소셜 로그인 연동

### Kakao Developers 설정
1. [Kakao Developers](https://developers.kakao.com) 접속
2. 애플리케이션 생성
3. 플랫폼 설정 → Web → 사이트 도메인 추가:
   ```
   http://localhost:8090
   ```
4. 카카오 로그인 → Redirect URI 등록:
   ```
   http://localhost:8090/realms/msa-realm/broker/kakao/endpoint
   ```

### Keycloak에 Generic OIDC Provider로 Kakao 추가
1. **Identity Providers** → "Add provider" → "OpenID Connect v1.0"
2. 설정:
   ```
   Alias: kakao
   Display Name: Kakao
   Discovery endpoint: https://kauth.kakao.com/.well-known/openid-configuration
   
   또는 수동 설정:
   Authorization URL: https://kauth.kakao.com/oauth/authorize
   Token URL: https://kauth.kakao.com/oauth/token
   User Info URL: https://kapi.kakao.com/v2/user/me
   
   Client ID: [Kakao REST API 키]
   Client Secret: [Kakao Client Secret]
   Client Authentication: Client secret sent as post
   ```
3. "Save" 클릭

## 6. Gateway 클라이언트 설정

### 클라이언트 생성
1. **Clients** → "Create client"
2. General Settings:
   ```
   Client type: OpenID Connect
   Client ID: gateway-client
   Name: MSA Gateway Client
   Always display in UI: OFF
   ```
3. Capability config:
   ```
   Client authentication: ON
   Authorization: ON
   Standard flow: ON (Authorization Code Flow)
   Direct access grants: ON (Resource Owner Password)
   ```
4. Login settings:
   ```
   Root URL: http://localhost:8080
   Home URL: http://localhost:8080
   Valid redirect URIs: 
     - http://localhost:8080/*
     - http://127.0.0.1:8080/*
   Valid post logout redirect URIs:
     - http://localhost:8080
   Web origins: 
     - http://localhost:8080
     - +
   ```

### 클라이언트 시크릿 확인
1. **Clients** → "gateway-client" → **Credentials** 탭
2. Client Secret 복사 (Spring Boot 설정에 사용)

### 클라이언트 스코프 설정
1. **Client scopes** 탭
2. Assigned default client scopes에 다음 포함 확인:
   - openid
   - profile
   - email
   - roles
   - web-origins

## 7. Gateway 연동 테스트

### Client Secret 환경 변수 설정
```bash
# Keycloak에서 복사한 Client Secret을 환경 변수로 설정
export KEYCLOAK_CLIENT_SECRET="복사한-클라이언트-시크릿"

# 또는 .env 파일에 추가
echo "KEYCLOAK_CLIENT_SECRET=복사한-클라이언트-시크릿" >> .env
```

### Gateway 서비스 시작
```bash
# Gateway 서비스 시작 (Client Secret 설정 후)
docker-compose -f docker-compose-local.yml up -d gateway

# Gateway 로그 확인
docker-compose -f docker-compose-local.yml logs -f gateway
```

### 연동 테스트
```bash
# 1. 로그인 정보 확인
curl http://localhost:8080/login-info

# 2. 브라우저에서 테스트
# http://localhost:8080 접속
# - Keycloak 로그인 링크 클릭
# - 소셜 로그인 버튼들 확인
# - 로그인 후 사용자 정보 확인: /user

# 3. 사용자 정보 엔드포인트 (로그인 후)
curl http://localhost:8080/user
```

## 📋 현재 Spring Boot 연동 상태

### ✅ **이미 구성 완료**
- `application.yaml` - Keycloak OAuth2 설정 완료
- `KeycloakSecurityConfig.java` - 보안 설정 완료  
- `AuthController.java` - 인증 컨트롤러 구현 완료
- Docker Compose 환경 변수 설정

### 🟡 **사용자 설정 필요**
1. **Keycloak Realm 생성**: `msa-realm`
2. **Gateway Client 생성**: `gateway-client` 
3. **Client Secret 환경 변수**: `KEYCLOAK_CLIENT_SECRET`
4. **소셜 로그인 Provider 추가** (선택사항)

## 🎯 다음 단계

### 소셜 로그인 완전 구성을 위해:
1. ✅ **Keycloak 및 Realm 설정**
2. ✅ **Gateway Client 설정**  
3. 🟡 **Google Provider 추가** (4번 섹션 참고)
4. 🟡 **GitHub Provider 추가** (5번 섹션 참고)
5. 🟡 **Gateway 서비스 시작 및 테스트**

### 테스트 시나리오
1. **기본 Keycloak 로그인**: 관리자 콘솔에서 생성한 사용자
2. **Google 소셜 로그인**: Google 계정으로 로그인
3. **GitHub 소셜 로그인**: GitHub 계정으로 로그인
4. **통합 사용자 관리**: 모든 로그인이 Keycloak에서 통합 관리

## 📚 추가 참고 자료

### 관련 문서
- **빠른 설정**: [`keycloak/README.md`](./keycloak/README.md)
- **Google 직접 연동**: [`GOOGLE_OAUTH2_SETUP.md`](./GOOGLE_OAUTH2_SETUP.md)
- **전체 프로젝트**: [`README.md`](./README.md)
- **YAML 설정**: [`gateway/src/main/resources/ESSENTIAL_YAML_CONFIG.md`](./gateway/src/main/resources/ESSENTIAL_YAML_CONFIG.md)

### 공식 문서
- [Keycloak 26.0 문서](https://www.keycloak.org/documentation)
- [Spring Security OAuth2](https://docs.spring.io/spring-security/reference/reactive/oauth2/index.html)
- [OpenID Connect](https://openid.net/connect/)

---
📅 **최종 업데이트**: 2025-09-01  
🎯 **현재 구성**: Keycloak 26.0 + Spring Boot 3.5.5 + Docker 환경