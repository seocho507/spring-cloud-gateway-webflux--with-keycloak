@echo off

REM =============================================================================
REM MSA Gateway Local Environment Stop Script (Windows)
REM =============================================================================

set COMPOSE_FILE=docker-compose-local.yml

echo ========================================
echo   Stopping MSA Local Environment
echo ========================================

echo Stopping all services...
docker-compose -f %COMPOSE_FILE% down --remove-orphans

if errorlevel 1 (
    echo [ERROR] Error occurred while stopping services
    pause
    exit /b 1
) else (
    echo [OK] All services stopped successfully!
)

echo.
set /p "remove_volumes=Do you want to remove data volumes (database, logs)? (y/N): "

if /i "%remove_volumes%"=="y" (
    echo [WARNING] Removing data volumes...
    docker-compose -f %COMPOSE_FILE% down -v
    
    if errorlevel 1 (
        echo [ERROR] Error occurred while removing volumes
        pause
        exit /b 1
    ) else (
        echo [OK] Volumes removed successfully!
    )
) else (
    echo [WARNING] Data volumes preserved
)

echo.
set /p "cleanup=Do you want to clean up unused Docker resources? (y/N): "

if /i "%cleanup%"=="y" (
    echo Cleaning up unused Docker resources...
    docker system prune -f
    echo [OK] Docker cleanup completed!
)

echo.
echo [OK] Environment cleanup completed!
echo To restart: scripts\local-test.bat
echo.
pause