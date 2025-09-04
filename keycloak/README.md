# Keycloak 인증 서버

OAuth2/OIDC 기반 통합 인증 및 소셜 로그인을 제공하는 Keycloak 설정 가이드입니다.

## 📁 문서 구조

- [`README.md`](./README.md) - 이 파일, 기본 설정 가이드
- [`SOCIAL_LOGIN_SETUP.md`](./SOCIAL_LOGIN_SETUP.md) - 소셜 로그인 상세 설정
- [`GOOGLE_SETUP.md`](./GOOGLE_SETUP.md) - Google OAuth2 연동 가이드

# Keycloak 빠른 설정 가이드

## 1. Keycloak 시작
```bash
# Docker Compose로 시작
docker-compose -f docker-compose-local.yml up -d keycloak-db keycloak

# 준비 확인 (1-2분 소요)
curl http://localhost:8090/health
```

## 2. 관리자 콘솔 접속
- URL: http://localhost:8090
- Username: `admin`
- Password: `admin123`

## 3. Realm 생성 (필수)
1. 왼쪽 상단 "Master" 드롭다운 → "Create Realm"
2. Realm name: `msa-realm`
3. "Create" 클릭

## 4. Gateway Client 생성 (필수)
1. **Clients** → "Create client"
2. 설정:
   ```
   Client ID: gateway-client
   Client type: OpenID Connect
   ```
3. **Capability config**:
   - Client authentication: ON
   - Standard flow: ON
4. **Login settings**:
   ```
   Valid redirect URIs: http://localhost:8080/*
   Web origins: +
   ```
5. **Credentials** 탭에서 Client Secret 복사

## 5. 소셜 로그인 추가 (선택)

### Google 연동
1. **Identity Providers** → "Add provider" → "Google"
2. Google Cloud Console에서 OAuth 2.0 클라이언트 생성
3. Redirect URI: `http://localhost:8090/realms/msa-realm/broker/google/endpoint`
4. Client ID와 Secret 입력

### GitHub 연동
1. **Identity Providers** → "Add provider" → "GitHub"
2. GitHub OAuth App 생성
3. Callback URL: `http://localhost:8090/realms/msa-realm/broker/github/endpoint`
4. Client ID와 Secret 입력

## 6. 테스트 사용자 생성
1. **Users** → "Create new user"
2. Username: `testuser`
3. **Credentials** 탭 → Password 설정
4. Temporary: OFF

## 7. Gateway 연동 확인
```bash
# Gateway 재시작
docker-compose -f docker-compose-local.yml restart gateway

# 로그인 테스트
curl http://localhost:8080/login-info
```

## 8. 브라우저 테스트
1. http://localhost:8080 접속
2. Keycloak 로그인 페이지로 리디렉션
3. 소셜 로그인 버튼 확인
4. 로그인 후 Gateway로 리턴

## 문제 해결

### "Realm does not exist" 오류
→ Realm 생성 확인 (Step 3)

### "Invalid redirect_uri" 오류
→ Client의 Valid redirect URIs 확인

### 소셜 로그인 버튼이 안 보임
→ Identity Provider가 Enabled 상태인지 확인