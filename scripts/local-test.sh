#!/bin/bash

# =============================================================================
# MSA Gateway Local Test Environment
# Based on successful integration test results (2025-09-01)
# =============================================================================

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

# Configuration
PROJECT_NAME="MSA Gateway"
COMPOSE_FILE="docker-compose-local.yml"
SERVICES_CORE="keycloak-db redis keycloak gateway nginx"
SERVICES_MONITORING="prometheus grafana"

# Functions
print_header() {
    echo -e "${CYAN}========================================${NC}"
    echo -e "${CYAN}  $PROJECT_NAME - Local Test Environment${NC}"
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

check_docker() {
    if ! docker info >/dev/null 2>&1; then
        print_error "Docker is not running. Please start Docker Desktop."
        exit 1
    fi
    print_success "Docker is running"
}

check_env_file() {
    if [ ! -f .env ]; then
        print_warning "No .env file found. Copying from .env.example..."
        if [ -f .env.example ]; then
            cp .env.example .env
            print_success "Created .env file from template"
            echo -e "${RED}⚠️  IMPORTANT: Update the following in .env file:${NC}"
            echo -e "   • KEYCLOAK_CLIENT_SECRET=your-actual-keycloak-secret"
            echo -e "   • REDIS_PASSWORD=your-secure-redis-password"  
            echo -e "   • POSTGRES_PASSWORD=your-secure-db-password"
            echo -e "   • GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET for OAuth2"
            echo -e "${YELLOW}Script will continue with placeholder values - update for production use${NC}"
        else
            print_error ".env.example file not found"
            exit 1
        fi
    else
        print_success ".env file exists"
        # Check for placeholder values
        if grep -q "CHANGE_ME" .env 2>/dev/null; then
            print_warning "Found placeholder values in .env file"
            echo -e "${YELLOW}Please update CHANGE_ME_* values in .env for production use${NC}"
        fi
    fi
}

wait_for_service() {
    local service_name=$1
    local url=$2
    local max_attempts=${3:-30}
    
    echo -e "${YELLOW}Waiting for $service_name to be ready...${NC}"
    
    for ((i=1; i<=max_attempts; i++)); do
        if curl -s "$url" >/dev/null 2>&1; then
            print_success "$service_name is ready!"
            return 0
        fi
        echo -n "."
        sleep 2
    done
    
    print_error "$service_name failed to start within $(($max_attempts * 2)) seconds"
    return 1
}

build_gateway() {
    print_step "2" "Building Gateway service..."
    cd gateway
    if [ -f Dockerfile ]; then
        if docker build -t msa-gateway:local . >/dev/null 2>&1; then
            print_success "Gateway image built successfully"
        else
            print_error "Gateway build failed"
            cd ..
            exit 1
        fi
    else
        print_warning "Dockerfile not found in gateway directory"
    fi
    cd ..
}

start_infrastructure() {
    print_step "3" "Starting infrastructure services..."
    
    # Start database and cache first
    print_step "3a" "Starting PostgreSQL and Redis..."
    docker-compose -f $COMPOSE_FILE up -d keycloak-db redis
    
    print_step "3b" "Waiting for PostgreSQL..."
    sleep 15
    
    # Start Keycloak
    print_step "3c" "Starting Keycloak..."
    docker-compose -f $COMPOSE_FILE up -d keycloak
    
    # Wait for Keycloak
    wait_for_service "Keycloak" "http://localhost:8090" 60
}

wait_for_keycloak_port() {
    print_step "3d" "Waiting for Keycloak port to be ready..."
    local max_attempts=20
    local attempt=1
    
    while [ $attempt -le $max_attempts ]; do
        if curl -s --connect-timeout 2 http://localhost:8090 >/dev/null 2>&1; then
            print_success "Keycloak port is ready!"
            return 0
        fi
        
        if [ $((attempt % 5)) -eq 0 ]; then
            echo -n " (${attempt}/${max_attempts})"
        else
            echo -n "."
        fi
        
        sleep 3
        attempt=$((attempt + 1))
    done
    
    print_error "Keycloak failed to become healthy after $((max_attempts * 10)) seconds"
    return 1
}

start_application_services() {
    print_step "4" "Starting application services..."
    
    # Start Gateway with proper dependencies  
    print_step "4a" "Starting Gateway..."
    docker-compose -f $COMPOSE_FILE up -d gateway
    
    # Wait for Gateway
    wait_for_service "Gateway" "http://localhost:8080/actuator/health" 30
    
    # Start Nginx with proper dependencies
    print_step "4b" "Starting Nginx reverse proxy..."
    docker-compose -f $COMPOSE_FILE up -d nginx
    
    # Wait for Nginx
    wait_for_service "Nginx" "http://localhost:80/nginx-health" 15
}

run_integration_tests() {
    print_step "5" "Running integration tests..."
    
    echo -e "${CYAN}Testing core endpoints:${NC}"
    
    # Test Nginx health
    if curl -s "http://localhost:80/nginx-health" | grep -q "healthy"; then
        print_success "Nginx health check: PASSED"
    else
        print_error "Nginx health check: FAILED"
        return 1
    fi
    
    # Test Gateway health through Nginx
    if curl -s "http://localhost:80/actuator/health" | grep -q "UP"; then
        print_success "Gateway health via Nginx: PASSED"
    else
        print_error "Gateway health via Nginx: FAILED"
        return 1
    fi
    
    # Test Gateway health direct
    if curl -s "http://localhost:8080/actuator/health" | grep -q "UP"; then
        print_success "Gateway direct health check: PASSED"
    else
        print_error "Gateway direct health check: FAILED"
        return 1
    fi
    
    # Test authentication endpoints through Nginx
    if curl -s "http://localhost:80/login" | grep -q "Login with OAuth 2.0"; then
        print_success "Login page via Nginx: PASSED"
    else
        print_error "Login page via Nginx: FAILED"
        return 1
    fi
    
    # Test OAuth2 redirects through Nginx  
    if curl -s -I "http://localhost:80/oauth2/authorization/google" | grep -q "302"; then
        print_success "Google OAuth2 via Nginx: PASSED"
    else
        print_error "Google OAuth2 via Nginx: FAILED"
        return 1
    fi
    
    # Test Keycloak connectivity
    if curl -s "http://localhost:8090/realms/msa-realm" | grep -q "msa-realm"; then
        print_success "Keycloak realm direct: PASSED"
    else
        print_error "Keycloak realm direct: FAILED"
        return 1
    fi
    
    # Test Keycloak through Nginx
    if curl -s "http://localhost:80/realms/msa-realm" | grep -q "msa-realm"; then
        print_success "Keycloak realm via Nginx: PASSED"
    else
        print_error "Keycloak realm via Nginx: FAILED"
        return 1
    fi
    
    print_success "All integration tests PASSED!"
}

show_access_info() {
    echo -e "\n${CYAN}========================================${NC}"
    echo -e "${CYAN}  Local Test Environment Ready!${NC}"
    echo -e "${CYAN}========================================${NC}"
    
    echo -e "\n${GREEN}🌐 Main Access Points (via Nginx):${NC}"
    echo -e "  Main Proxy:     ${YELLOW}http://localhost${NC} (Port 80 - Nginx)"
    echo -e "  Gateway Direct: ${YELLOW}http://localhost:8080${NC}"
    echo -e "  Keycloak Admin: ${YELLOW}http://localhost:8090${NC} (admin/admin123)"
    
    echo -e "\n${GREEN}🔐 Authentication Test URLs:${NC}"
    echo -e "  Login (Nginx):  ${YELLOW}http://localhost/login${NC}"
    echo -e "  Login (Direct): ${YELLOW}http://localhost:8080/login${NC}"
    echo -e "  Google OAuth2:  ${YELLOW}http://localhost/oauth2/authorization/google${NC}"
    echo -e "  Keycloak OAuth2: ${YELLOW}http://localhost/oauth2/authorization/keycloak${NC}"
    
    echo -e "\n${GREEN}🏥 Health Checks:${NC}"
    echo -e "  Nginx Health:   ${YELLOW}http://localhost/nginx-health${NC}"
    echo -e "  Gateway (Nginx): ${YELLOW}http://localhost/actuator/health${NC}"
    echo -e "  Gateway Direct: ${YELLOW}http://localhost:8080/actuator/health${NC}"
    echo -e "  Keycloak Realm: ${YELLOW}http://localhost:8090/realms/msa-realm${NC}"
    
    echo -e "\n${GREEN}📊 Current Status:${NC}"
    docker-compose -f $COMPOSE_FILE ps --format "table {{.Name}}\\t{{.Status}}\\t{{.Ports}}"
    
    echo -e "\n${BLUE}💡 Next Steps:${NC}"
    echo -e "  1. Add Google redirect URI: ${YELLOW}http://localhost:8080/login/oauth2/code/google${NC}"
    echo -e "  2. Test OAuth2 login flow"
    echo -e "  3. Check logs: ${YELLOW}docker-compose -f $COMPOSE_FILE logs -f gateway${NC}"
    
    echo -e "\n${RED}🛑 To Stop:${NC} ${YELLOW}./scripts/local-stop.sh${NC}"
}

# Main execution
main() {
    print_header
    
    print_step "1" "Checking prerequisites..."
    check_docker
    check_env_file
    
    print_step "1b" "Stopping existing containers..."
    docker-compose -f $COMPOSE_FILE down --remove-orphans >/dev/null 2>&1
    
    build_gateway
    start_infrastructure
    start_application_services
    run_integration_tests
    show_access_info
}

# Error handling
set -e
trap 'print_error "Script failed at line $LINENO"' ERR

# Run main function
main "$@"