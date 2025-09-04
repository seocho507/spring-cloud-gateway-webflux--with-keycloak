@echo off
setlocal enabledelayedexpansion

REM =============================================================================
REM MSA Gateway Local Test Environment (Windows)
REM Based on successful integration test results (2025-09-01)
REM =============================================================================

set PROJECT_NAME=MSA Gateway
set COMPOSE_FILE=docker-compose-local.yml

echo ========================================
echo   %PROJECT_NAME% - Local Test Environment
echo ========================================

REM Step 1: Check prerequisites
echo Step 1: Checking prerequisites...

REM Check Docker
docker info >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker is not running. Please start Docker Desktop.
    pause
    exit /b 1
)
echo [OK] Docker is running

REM Check .env file
if not exist .env (
    echo [WARNING] No .env file found. Copying from .env.example...
    if exist .env.example (
        copy .env.example .env >nul
        echo [OK] Created .env file from template
        echo [WARNING] IMPORTANT: Update the following in .env file:
        echo    * KEYCLOAK_CLIENT_SECRET=your-actual-keycloak-secret
        echo    * REDIS_PASSWORD=your-secure-redis-password
        echo    * POSTGRES_PASSWORD=your-secure-db-password
        echo    * GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET for OAuth2
        echo [WARNING] Script will continue with placeholder values - update for production use
    ) else (
        echo [ERROR] .env.example file not found
        pause
        exit /b 1
    )
) else (
    echo [OK] .env file exists
    findstr "CHANGE_ME" .env >nul 2>&1
    if not errorlevel 1 (
        echo [WARNING] Found placeholder values in .env file
        echo [WARNING] Please update CHANGE_ME_* values in .env for production use
    )
)

REM Stop existing containers
echo Step 1b: Stopping existing containers...
docker-compose -f %COMPOSE_FILE% down --remove-orphans >nul 2>&1

REM Step 2: Build Gateway
echo Step 2: Building Gateway service...
cd gateway
if exist Dockerfile (
    docker build -t msa-gateway:local . >nul 2>&1
    if errorlevel 1 (
        echo [ERROR] Gateway build failed
        cd ..
        pause
        exit /b 1
    )
    echo [OK] Gateway image built successfully
) else (
    echo [WARNING] Dockerfile not found in gateway directory
)
cd ..

REM Step 3: Start infrastructure
echo Step 3: Starting infrastructure services...

echo Step 3a: Starting PostgreSQL and Redis...
docker-compose -f %COMPOSE_FILE% up -d keycloak-db redis

echo Step 3b: Waiting for PostgreSQL...
timeout /t 15 /nobreak >nul

echo Step 3c: Starting Keycloak...
docker-compose -f %COMPOSE_FILE% up -d keycloak

echo Step 3d: Waiting for Keycloak to be ready...
echo This may take 1-2 minutes...
:wait_keycloak
curl -s http://localhost:8090 >nul 2>&1
if errorlevel 1 (
    echo Waiting for Keycloak...
    timeout /t 10 /nobreak >nul
    goto wait_keycloak
)
echo [OK] Keycloak is ready!

echo Step 3d: Waiting for Keycloak to be healthy...
:wait_keycloak_healthy
docker-compose -f %COMPOSE_FILE% ps keycloak | find "healthy" >nul 2>&1
if errorlevel 1 (
    echo Waiting for Keycloak health check...
    timeout /t 10 /nobreak >nul
    goto wait_keycloak_healthy
)
echo [OK] Keycloak is healthy!

REM Step 4: Start application services
echo Step 4: Starting application services...
echo Step 4a: Starting Gateway...
docker-compose -f %COMPOSE_FILE% up -d gateway

echo Step 4b: Waiting for Gateway...
timeout /t 15 /nobreak >nul

echo Step 4c: Starting Nginx reverse proxy...
docker-compose -f %COMPOSE_FILE% up -d nginx

echo Step 4d: Waiting for Nginx...
timeout /t 10 /nobreak >nul

REM Step 5: Run integration tests
echo Step 5: Running integration tests...

echo Testing core endpoints:

REM Test Nginx health
curl -s "http://localhost/nginx-health" | find "healthy" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Nginx health check: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Nginx health check: PASSED
)

REM Test Gateway health through Nginx
curl -s "http://localhost/actuator/health" | find "UP" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Gateway health via Nginx: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Gateway health via Nginx: PASSED
)

REM Test Gateway health direct
curl -s "http://localhost:8080/actuator/health" | find "UP" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Gateway direct health check: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Gateway direct health check: PASSED
)

REM Test login page through Nginx
curl -s "http://localhost/login" | find "Login with OAuth 2.0" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Login page via Nginx: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Login page via Nginx: PASSED
)

REM Test Keycloak realm direct
curl -s "http://localhost:8090/realms/msa-realm" | find "msa-realm" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Keycloak realm direct: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Keycloak realm direct: PASSED
)

REM Test Keycloak realm through Nginx
curl -s "http://localhost/realms/msa-realm" | find "msa-realm" >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Keycloak realm via Nginx: FAILED
    pause
    exit /b 1
) else (
    echo [OK] Keycloak realm via Nginx: PASSED
)

echo [OK] All integration tests PASSED!

REM Show access information
echo.
echo ========================================
echo   Local Test Environment Ready!
echo ========================================
echo.
echo Main Access Points (via Nginx):
echo   Main Proxy:     http://localhost (Port 80 - Nginx)
echo   Gateway Direct: http://localhost:8080
echo   Keycloak Admin: http://localhost:8090 (admin/admin123)
echo.
echo Authentication Test URLs:
echo   Login (Nginx):  http://localhost/login
echo   Login (Direct): http://localhost:8080/login
echo   Google OAuth2:  http://localhost/oauth2/authorization/google
echo   Keycloak OAuth2: http://localhost/oauth2/authorization/keycloak
echo.
echo Health Checks:
echo   Nginx Health:   http://localhost/nginx-health
echo   Gateway (Nginx): http://localhost/actuator/health
echo   Gateway Direct: http://localhost:8080/actuator/health
echo   Keycloak Realm: http://localhost:8090/realms/msa-realm
echo.
echo Current Status:
docker-compose -f %COMPOSE_FILE% ps
echo.
echo Next Steps:
echo   1. Add Google redirect URI: http://localhost:8080/login/oauth2/code/google
echo   2. Test OAuth2 login flow
echo   3. Check logs: docker-compose -f %COMPOSE_FILE% logs -f gateway
echo.
echo To Stop: scripts\local-stop.bat
echo.
pause