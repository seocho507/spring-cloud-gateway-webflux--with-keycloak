package com.seocho507.gateway.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Build 정보를 제공하는 컨트롤러
 * CI/CD 파이프라인에서 주입된 빌드 정보를 노출
 */
@RestController
@RequestMapping("/api/build")
public class BuildInfoController {

    private final ResourceLoader resourceLoader;
    
    @Value("${spring.application.name:unknown}")
    private String applicationName;
    
    @Value("${spring.profiles.active:unknown}")
    private String activeProfiles;

    public BuildInfoController(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    /**
     * 빌드 정보 조회
     * @return 빌드 정보 맵
     */
    @GetMapping("/info")
    public Mono<ResponseEntity<Map<String, Object>>> getBuildInfo() {
        return Mono.fromCallable(this::loadBuildInfo)
            .map(buildInfo -> {
                Map<String, Object> response = new HashMap<>();
                response.put("application", applicationName);
                response.put("profiles", activeProfiles);
                response.put("serverTime", Instant.now().toString());
                response.put("build", buildInfo);
                return ResponseEntity.ok(response);
            })
            .onErrorReturn(ResponseEntity.ok(createFallbackBuildInfo()));
    }

    /**
     * 헬스체크용 간단한 빌드 정보
     * @return 간단한 빌드 정보
     */
    @GetMapping("/version")
    public Mono<ResponseEntity<Map<String, String>>> getVersion() {
        return Mono.fromCallable(this::loadBuildVersion)
            .map(ResponseEntity::ok)
            .onErrorReturn(ResponseEntity.ok(Map.of("version", "unknown")));
    }

    /**
     * build-info.properties 파일에서 빌드 정보 로드
     */
    private Map<String, Object> loadBuildInfo() {
        Map<String, Object> buildInfo = new HashMap<>();
        
        try {
            Resource resource = resourceLoader.getResource("classpath:build-info.properties");
            if (resource.exists()) {
                Properties props = new Properties();
                try (InputStream inputStream = resource.getInputStream()) {
                    props.load(inputStream);
                    props.forEach((key, value) -> buildInfo.put(key.toString(), value));
                }
            } else {
                return createFallbackBuildInfo();
            }
        } catch (IOException e) {
            return createFallbackBuildInfo();
        }
        
        return buildInfo;
    }

    /**
     * 버전 정보만 로드
     */
    private Map<String, String> loadBuildVersion() {
        try {
            Resource resource = resourceLoader.getResource("classpath:build-info.properties");
            if (resource.exists()) {
                Properties props = new Properties();
                try (InputStream inputStream = resource.getInputStream()) {
                    props.load(inputStream);
                    return Map.of(
                        "version", props.getProperty("build.version", "unknown"),
                        "commit", props.getProperty("build.git.commit", "unknown").substring(0, Math.min(8, props.getProperty("build.git.commit", "unknown").length())),
                        "branch", props.getProperty("build.git.branch", "unknown")
                    );
                }
            }
        } catch (IOException e) {
            // Fall through to return fallback
        }
        
        return Map.of(
            "version", "unknown",
            "commit", "unknown",
            "branch", "unknown"
        );
    }

    /**
     * 빌드 정보를 로드할 수 없을 때 사용할 기본값
     */
    private Map<String, Object> createFallbackBuildInfo() {
        Map<String, Object> fallback = new HashMap<>();
        fallback.put("build.version", "development");
        fallback.put("build.timestamp", "unknown");
        fallback.put("build.git.commit", "unknown");
        fallback.put("build.git.branch", "unknown");
        fallback.put("build.gradle.version", "unknown");
        fallback.put("build.java.version", System.getProperty("java.version"));
        return fallback;
    }
}