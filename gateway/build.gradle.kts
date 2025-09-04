plugins {
    java
    kotlin("jvm") version "2.1.0"
    kotlin("plugin.spring") version "2.1.0"
    id("org.springframework.boot") version "3.5.5"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.seocho507"
// Support for CI/CD build arguments
version = project.findProperty("version")?.toString() ?: "0.0.1-SNAPSHOT"
description = "Spring Cloud Gateway"

// Build information for CI/CD
val buildTimestamp = project.findProperty("buildTimestamp")?.toString() ?: "unknown"
val gitCommit = project.findProperty("gitCommit")?.toString() ?: "unknown"
val gitBranch = project.findProperty("gitBranch")?.toString() ?: "unknown"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

configurations {
    compileOnly {
        extendsFrom(configurations.annotationProcessor.get())
    }
}

repositories {
    mavenCentral()
}

extra["springCloudVersion"] = "2025.0.0"

dependencies {
//    Kotlin
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")
    implementation("io.projectreactor.kotlin:reactor-kotlin-extensions")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    
//    Gateway
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webflux")
    implementation("org.springframework.cloud:spring-cloud-starter-circuitbreaker-reactor-resilience4j")

//    Web
    implementation("org.springframework.boot:spring-boot-starter-webflux")

//    Eureka
    implementation("org.springframework.cloud:spring-cloud-starter-netflix-eureka-client")

//    Redis
    implementation("org.springframework.boot:spring-boot-starter-data-redis-reactive")

//    Authentication
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    
//    JWT
    implementation("io.jsonwebtoken:jjwt-api:0.11.5")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.11.5")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.11.5")

//    Monitoring
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    
//    Caching
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("com.github.ben-manes.caffeine:caffeine")

//    Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

//    Test
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("io.projectreactor:reactor-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testImplementation("io.mockk:mockk:1.13.16")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:${property("springCloudVersion")}")
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    compilerOptions {
        freeCompilerArgs.set(listOf("-Xjsr305=strict"))
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Generate build info for CI/CD
tasks.register("generateBuildInfo") {
    doLast {
        val buildInfoFile = file("src/main/resources/build-info.properties")
        buildInfoFile.parentFile.mkdirs()
        buildInfoFile.writeText("""
            build.version=${version}
            build.timestamp=${buildTimestamp}
            build.git.commit=${gitCommit}
            build.git.branch=${gitBranch}
            build.gradle.version=${gradle.gradleVersion}
            build.java.version=${JavaVersion.current()}
        """.trimIndent())
    }
}

tasks.named("processResources") {
    dependsOn("generateBuildInfo")
}
