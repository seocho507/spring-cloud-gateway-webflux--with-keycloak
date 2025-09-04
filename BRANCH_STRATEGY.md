# 🌳 Branch Strategy: Java vs Kotlin Gateway

## 📋 Overview
이 프로젝트는 **Java 원본**과 **Kotlin 최적화** 버전을 별도 브랜치로 관리합니다. 
두 버전 모두 동일한 기능을 제공하지만, 서로 다른 언어적 특성과 최적화 방법을 보여줍니다.

## 🔀 Branch Structure

### 🔵 `java-version` - Original Java Implementation
```
git checkout java-version
```
- **언어**: Java 17
- **특징**: 전통적인 Java 패턴과 Spring Boot 구현
- **장점**: Java 생태계 호환성, 기존 팀 친화성
- **용도**: Java 기반 프로젝트, 기존 시스템 통합

#### 📂 Java Version Structure
```
gateway/src/main/java/com/seocho507/gateway/
├── GatewayApplication.java
├── domain/
│   └── UserSession.java
├── service/
│   ├── UserSessionService.java
│   └── JwtTokenService.java
├── controller/
│   ├── AuthController.java
│   └── AdminController.java
├── config/
│   ├── RedisConfig.java
│   └── KeycloakSecurityConfig.java
├── client/
│   └── UserSessionClient.java
└── filter/
    └── SessionValidationFilter.java
```

### 🟢 `kotlin-version` - Kotlin Optimized Implementation  
```
git checkout kotlin-version
```
- **언어**: Kotlin + Java 17
- **특징**: 현대적인 Kotlin 관용구와 고급 최적화
- **장점**: 타입 안전성, 함수형 프로그래밍, 간결성
- **용도**: 신규 프로젝트, 고성능 요구사항

#### 📂 Kotlin Version Structure
```
gateway/src/main/kotlin/com/seocho507/gateway/
├── GatewayApplication.kt
├── domain/
│   ├── UserSession.kt
│   ├── SessionTypes.kt (Sealed Classes)
│   └── ValueTypes.kt (Value Classes)
├── service/
│   ├── UserSessionService.kt (interface)
│   ├── UserSessionServiceImpl.kt
│   ├── JwtTokenService.kt (interface)
│   └── JwtTokenServiceImpl.kt
├── controller/
│   ├── AuthController.kt
│   ├── AdminController.kt
│   └── dto/
│       └── AuthDtos.kt (Data Classes)
├── config/
│   ├── RedisConfig.kt
│   └── KeycloakSecurityConfig.kt
├── client/
│   └── UserSessionClient.kt
├── filter/
│   └── SessionValidationFilter.kt
└── extensions/
    ├── OAuth2Extensions.kt
    ├── CollectionExtensions.kt
    ├── ScopeFunctionExtensions.kt
    └── ValueTypeExtensions.kt
```

### 🔴 `master` - Base Branch (Java Original)
- **용도**: 기본 참조 브랜치 (java-version과 동일)
- **상태**: Java 원본 유지

## 🚀 Kotlin Version 최적화 특징

### 1. 🧩 Extension Functions
```kotlin
// Before (Java)
String email = extractAttribute(oauth2User, "email");

// After (Kotlin Extension)  
val email = oauth2User.safeGetEmail()
```

### 2. 🔒 Sealed Classes for Type Safety
```kotlin
sealed class SessionValidationResult {
    data class Valid(val session: UserSession) : SessionValidationResult()
    sealed class Invalid : SessionValidationResult() {
        data class Expired(val error: String) : Invalid()
        data class NotFound(val error: String) : Invalid()
    }
}
```

### 3. 📈 Collection Optimizations
```kotlin
// Lazy evaluation with Sequences
return sessions.asSequence()
    .filter { it.isActive }
    .chunked(50) // Batch processing
    .map { processSessionBatch(it) }
    .toList()
```

### 4. 🛡️ Value Classes (Zero Runtime Cost)
```kotlin
@JvmInline
value class SessionId(val value: String) {
    init {
        require(value.isNotBlank()) { "Session ID cannot be blank" }
    }
}
```

### 5. 🎯 Scope Functions
```kotlin
// Builder pattern with apply
val session = UserSession.builder().apply {
    sessionId(generateId())
    userId(user.name)
    email(user.safeGetEmail())
    active(true)
}.build()
```

## 🏗️ Build Commands

### Java Version Build
```bash
git checkout java-version
docker build -f gateway/Dockerfile gateway --tag gateway-java:latest
```

### Kotlin Version Build  
```bash
git checkout kotlin-version
docker build -f gateway/Dockerfile gateway --tag gateway-kotlin:latest
```

## 📊 Performance Comparison

| 특성 | Java Version | Kotlin Version |
|------|-------------|----------------|
| **타입 안전성** | ⭐⭐⭐ Runtime 검사 | ⭐⭐⭐⭐⭐ Compile time 검사 |
| **코드 간결성** | ⭐⭐⭐ 표준 Java | ⭐⭐⭐⭐⭐ 30% 단축 |
| **함수형 프로그래밍** | ⭐⭐ Stream API | ⭐⭐⭐⭐⭐ Extension + Scope |
| **null 안전성** | ⭐⭐ Optional 사용 | ⭐⭐⭐⭐⭐ Built-in null safety |
| **컬렉션 처리** | ⭐⭐⭐ 표준 API | ⭐⭐⭐⭐⭐ Lazy + Batch processing |

## 🎯 사용 권장사항

### Java Version을 선택해야 하는 경우:
- 기존 Java 팀의 유지보수
- 레거시 시스템과의 호환성 중요
- Java 생태계 도구 의존성 높음

### Kotlin Version을 선택해야 하는 경우:
- 신규 프로젝트 시작
- 타입 안전성과 성능이 중요
- 현대적인 개발 방식 선호
- 함수형 프로그래밍 패턴 활용

## 🔄 Branch Management

### 새로운 기능 추가시:
1. 먼저 `java-version`에 구현
2. 동일 기능을 `kotlin-version`에 최적화하여 구현
3. 필요시 양쪽 브랜치 동기화

### 버그 수정시:
1. 해당 브랜치에서 수정
2. 다른 브랜치에도 동일한 로직 적용
3. 언어별 최적화 방법 적용

## 🏷️ Version Tags

### Java Version Tags
- `java-v1.0.0` - Initial Java implementation
- `java-v1.1.0` - Feature additions

### Kotlin Version Tags  
- `kotlin-v1.0.0` - Initial Kotlin migration
- `kotlin-v1.1.0` - Optimization enhancements

---

**📝 Note**: 두 버전 모두 동일한 API와 기능을 제공하므로, 클라이언트 측에서는 투명하게 사용할 수 있습니다.