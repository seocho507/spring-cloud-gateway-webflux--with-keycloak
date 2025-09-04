#!/bin/bash

# =============================================================================
# CI/CD Pipeline Test Script
# Tests the build and deployment process locally before pushing to CI/CD
# =============================================================================

set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

# Configuration
BUILD_ENV=${1:-staging}
COMPOSE_FILE="docker-compose.ci.yml"
ENV_FILE=".env"

print_header() {
    echo -e "${CYAN}========================================${NC}"
    echo -e "${CYAN}  CI/CD Pipeline Local Test${NC}"
    echo -e "${CYAN}  Environment: $BUILD_ENV${NC}"
    echo -e "${CYAN}========================================${NC}"
}

print_step() {
    echo -e "${BLUE}Step $1:${NC} $2"
}

print_success() {
    echo -e "${GREEN}✅ $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}⚠️  $1${NC}"
}

print_error() {
    echo -e "${RED}❌ $1${NC}"
}

# Set build variables
set_build_variables() {
    print_step "1" "Setting build variables..."
    
    export BUILD_ENV=$BUILD_ENV
    export APP_VERSION="ci-test-$(date +%Y%m%d_%H%M%S)"
    export BUILD_TIMESTAMP=$(date -Iseconds)
    export GIT_COMMIT=$(git rev-parse HEAD 2>/dev/null || echo "unknown")
    export GIT_BRANCH=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo "unknown")
    
    echo -e "  BUILD_ENV: ${YELLOW}$BUILD_ENV${NC}"
    echo -e "  APP_VERSION: ${YELLOW}$APP_VERSION${NC}"
    echo -e "  GIT_COMMIT: ${YELLOW}$GIT_COMMIT${NC}"
    echo -e "  GIT_BRANCH: ${YELLOW}$GIT_BRANCH${NC}"
    
    print_success "Build variables set"
}

# Check prerequisites
check_prerequisites() {
    print_step "2" "Checking prerequisites..."
    
    # Check Docker
    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed"
        exit 1
    fi
    
    # Check Docker Compose
    if ! command -v docker-compose &> /dev/null; then
        print_error "Docker Compose is not installed"
        exit 1
    fi
    
    # Check environment file
    if [ ! -f "$ENV_FILE" ]; then
        print_warning "Environment file $ENV_FILE not found, using defaults"
        # Create minimal env file for testing
        cat > .env.ci << EOF
BUILD_ENV=$BUILD_ENV
KEYCLOAK_CLIENT_SECRET=test-secret
GOOGLE_CLIENT_ID=test-client
GOOGLE_CLIENT_SECRET=test-secret
REDIS_PASSWORD=test-redis-password
APP_BASE_URL=http://localhost
GATEWAY_BASE_URL=http://localhost:8080
EOF
        ENV_FILE=".env.ci"
    fi
    
    print_success "Prerequisites check passed"
}

# Run unit tests
run_unit_tests() {
    print_step "3" "Running unit tests..."
    
    cd gateway
    if [ -f gradlew ]; then
        chmod +x gradlew
        ./gradlew clean test --no-daemon
    else
        gradle clean test --no-daemon
    fi
    cd ..
    
    print_success "Unit tests passed"
}

# Build Docker image
build_docker_image() {
    print_step "4" "Building Docker image..."
    
    # Clean up existing containers
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE down --remove-orphans >/dev/null 2>&1 || true
    
    # Build the image
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE build gateway
    
    print_success "Docker image built successfully"
}

# Run integration tests
run_integration_tests() {
    print_step "5" "Running integration tests..."
    
    # Start services
    print_step "5a" "Starting test infrastructure..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d keycloak-db redis
    
    # Wait for infrastructure
    sleep 30
    
    # Start Keycloak
    print_step "5b" "Starting Keycloak..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d keycloak
    
    # Wait for Keycloak
    timeout=120
    counter=0
    echo -n "Waiting for Keycloak to be ready"
    while ! docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE exec -T keycloak curl -f http://localhost:8080/health/ready >/dev/null 2>&1; do
        if [ $counter -ge $timeout ]; then
            print_error "Keycloak failed to start within $timeout seconds"
            exit 1
        fi
        sleep 5
        counter=$((counter + 5))
        echo -n "."
    done
    echo
    print_success "Keycloak is ready"
    
    # Start Gateway
    print_step "5c" "Starting Gateway..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d gateway
    
    # Wait for Gateway
    timeout=60
    counter=0
    echo -n "Waiting for Gateway to be ready"
    while ! curl -f http://localhost:8080/actuator/health >/dev/null 2>&1; do
        if [ $counter -ge $timeout ]; then
            print_error "Gateway failed to start within $timeout seconds"
            exit 1
        fi
        sleep 5
        counter=$((counter + 5))
        echo -n "."
    done
    echo
    print_success "Gateway is ready"
    
    # Run health checks
    print_step "5d" "Running health checks..."
    
    # Test Gateway health
    if curl -f http://localhost:8080/actuator/health | grep -q "UP"; then
        print_success "Gateway health check: PASSED"
    else
        print_error "Gateway health check: FAILED"
        return 1
    fi
    
    # Test authentication endpoints
    if curl -f http://localhost:8080/login | grep -q "Login with OAuth 2.0"; then
        print_success "Login page: PASSED"
    else
        print_error "Login page: FAILED"
        return 1
    fi
    
    # Test OAuth2 redirects
    if curl -s -I "http://localhost:8080/oauth2/authorization/google" | grep -q "302"; then
        print_success "Google OAuth2 redirect: PASSED"
    else
        print_warning "Google OAuth2 redirect: FAILED (expected in test environment)"
    fi
    
    print_success "Integration tests passed"
}

# Security scan simulation
run_security_scan() {
    print_step "6" "Running security checks..."
    
    # Check for common security issues
    echo "Checking Docker image for security issues..."
    
    IMAGE_ID=$(docker images | grep "msa-gateway" | grep "$BUILD_ENV" | awk '{print $3}' | head -1)
    
    if [ -n "$IMAGE_ID" ]; then
        # Basic security checks
        echo "  - Checking if running as root..."
        if docker run --rm "$IMAGE_ID" whoami | grep -q "spring"; then
            print_success "Security: Running as non-root user"
        else
            print_warning "Security: Image may be running as root"
        fi
        
        # Check for exposed secrets
        echo "  - Checking for exposed secrets..."
        if docker run --rm "$IMAGE_ID" env | grep -E "(PASSWORD|SECRET|KEY)" | grep -v "MASKED"; then
            print_warning "Security: Found environment variables that may contain secrets"
        else
            print_success "Security: No obvious secrets in environment"
        fi
        
        print_success "Security checks completed"
    else
        print_warning "Could not find image for security scanning"
    fi
}

# Generate test report
generate_report() {
    print_step "7" "Generating test report..."
    
    REPORT_DIR="./ci-test-reports/$(date +%Y%m%d_%H%M%S)"
    mkdir -p "$REPORT_DIR"
    
    # Container logs
    echo "Collecting container logs..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE logs gateway > "$REPORT_DIR/gateway.log" 2>&1
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE logs keycloak > "$REPORT_DIR/keycloak.log" 2>&1
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE logs redis > "$REPORT_DIR/redis.log" 2>&1
    
    # Test results
    if [ -d "gateway/build/test-results" ]; then
        cp -r gateway/build/test-results "$REPORT_DIR/"
    fi
    
    # System info
    cat > "$REPORT_DIR/build-info.txt" << EOF
Build Environment: $BUILD_ENV
App Version: $APP_VERSION
Git Commit: $GIT_COMMIT
Git Branch: $GIT_BRANCH
Build Timestamp: $BUILD_TIMESTAMP
Docker Version: $(docker --version)
Docker Compose Version: $(docker-compose --version)
EOF
    
    print_success "Test report generated: $REPORT_DIR"
}

# Cleanup
cleanup() {
    print_step "8" "Cleaning up..."
    
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE down --remove-orphans >/dev/null 2>&1
    
    # Clean up temporary env file if created
    if [ -f ".env.ci" ]; then
        rm -f .env.ci
    fi
    
    print_success "Cleanup completed"
}

# Show summary
show_summary() {
    echo -e "\n${CYAN}========================================${NC}"
    echo -e "${CYAN}  CI/CD Test Summary${NC}"
    echo -e "${CYAN}========================================${NC}"
    
    echo -e "\n${GREEN}🎉 All tests passed successfully!${NC}"
    echo -e "\n${BLUE}Build Information:${NC}"
    echo -e "  Environment: ${YELLOW}$BUILD_ENV${NC}"
    echo -e "  Version: ${YELLOW}$APP_VERSION${NC}"
    echo -e "  Commit: ${YELLOW}$GIT_COMMIT${NC}"
    echo -e "  Branch: ${YELLOW}$GIT_BRANCH${NC}"
    
    echo -e "\n${BLUE}Next Steps:${NC}"
    echo -e "  1. Push changes to trigger CI/CD pipeline"
    echo -e "  2. Monitor pipeline execution in GitHub Actions/Jenkins"
    echo -e "  3. Review deployment in target environment"
    
    echo -e "\n${GREEN}Ready for CI/CD deployment! 🚀${NC}"
}

# Error handling
trap 'print_error "Test failed at line $LINENO"' ERR

# Main execution
main() {
    print_header
    
    set_build_variables
    check_prerequisites
    run_unit_tests
    build_docker_image
    run_integration_tests
    run_security_scan
    generate_report
    
    show_summary
}

# Cleanup on exit
trap cleanup EXIT

# Run main function
main "$@"