#!/bin/bash

# =============================================================================
# MSA Gateway Admin API Test Script
# Tests all admin endpoints and session management functionality
# =============================================================================

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

# Configuration
GATEWAY_URL="http://localhost:8080"
NGINX_URL="http://localhost"

# Functions
print_header() {
    echo -e "${CYAN}========================================${NC}"
    echo -e "${CYAN}  MSA Gateway Admin API Tests${NC}"
    echo -e "${CYAN}========================================${NC}"
}

print_test() {
    echo -e "${BLUE}Testing:${NC} $1"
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

test_endpoint() {
    local description=$1
    local url=$2
    local method=${3:-GET}
    local expected_status=${4:-200}
    
    print_test "$description"
    
    if [ "$method" = "GET" ]; then
        response=$(curl -s -w "\n%{http_code}" "$url")
    else
        response=$(curl -s -w "\n%{http_code}" -X "$method" "$url")
    fi
    
    # Split response and status code
    status_code=$(echo "$response" | tail -n1)
    response_body=$(echo "$response" | head -n -1)
    
    if [ "$status_code" = "$expected_status" ]; then
        print_success "$description - Status: $status_code"
        echo "   Response: $(echo "$response_body" | head -c 100)..."
    else
        print_error "$description - Expected: $expected_status, Got: $status_code"
        echo "   Response: $response_body"
        return 1
    fi
    
    return 0
}

test_json_field() {
    local description=$1
    local url=$2
    local field=$3
    local expected_type=$4
    
    print_test "$description"
    
    response=$(curl -s "$url")
    
    # Check if response contains the field
    if echo "$response" | grep -q "\"$field\""; then
        print_success "$description - Field '$field' exists"
        echo "   Response: $(echo "$response" | head -c 150)..."
        return 0
    else
        print_error "$description - Field '$field' missing"
        echo "   Response: $response"
        return 1
    fi
}

# Main test execution
main() {
    print_header
    
    echo -e "\n${CYAN}=== Basic Health Checks ===${NC}"
    test_endpoint "Admin API Health Check" "$GATEWAY_URL/admin/health"
    test_endpoint "Gateway Health Check" "$GATEWAY_URL/actuator/health"
    
    echo -e "\n${CYAN}=== Session Management Tests ===${NC}"
    test_endpoint "Get Active Session Count" "$GATEWAY_URL/admin/sessions/count"
    test_endpoint "Get Active Sessions List" "$GATEWAY_URL/admin/sessions/list"
    test_endpoint "Cleanup Expired Sessions" "$GATEWAY_URL/admin/sessions/cleanup" "POST"
    
    echo -e "\n${CYAN}=== Redis Management Tests ===${NC}"
    test_endpoint "Get Redis Keys" "$GATEWAY_URL/admin/redis/keys"
    test_endpoint "Get Redis Keys with Pattern" "$GATEWAY_URL/admin/redis/keys?pattern=spring:session:*"
    
    echo -e "\n${CYAN}=== JSON Field Validation ===${NC}"
    test_json_field "Session Count has activeSessionCount" "$GATEWAY_URL/admin/sessions/count" "activeSessionCount"
    test_json_field "Session Count has timestamp" "$GATEWAY_URL/admin/sessions/count" "timestamp"
    test_json_field "Sessions List has sessions array" "$GATEWAY_URL/admin/sessions/list" "sessions"
    test_json_field "Sessions List has count" "$GATEWAY_URL/admin/sessions/list" "count"
    test_json_field "Redis Keys has keys array" "$GATEWAY_URL/admin/redis/keys" "keys"
    test_json_field "Redis Keys has pattern" "$GATEWAY_URL/admin/redis/keys" "pattern"
    
    echo -e "\n${CYAN}=== Access Through Nginx Proxy ===${NC}"
    test_endpoint "Admin Health via Nginx" "$NGINX_URL/admin/health"
    test_endpoint "Session Count via Nginx" "$NGINX_URL/admin/sessions/count"
    test_endpoint "Sessions List via Nginx" "$NGINX_URL/admin/sessions/list"
    
    echo -e "\n${CYAN}=== Error Handling Tests ===${NC}"
    test_endpoint "Invalid Session Delete" "$GATEWAY_URL/admin/sessions/invalid-session-id" "DELETE" "200"
    
    echo -e "\n${CYAN}=== Performance Test ===${NC}"
    print_test "Multiple concurrent requests"
    
    # Run 5 concurrent requests to session count endpoint
    for i in {1..5}; do
        curl -s "$GATEWAY_URL/admin/sessions/count" &
    done
    wait
    print_success "Concurrent requests completed"
    
    echo -e "\n${CYAN}=== Summary ===${NC}"
    echo -e "${GREEN}Admin API testing completed!${NC}"
    echo -e "${BLUE}Available Admin Endpoints:${NC}"
    echo -e "  GET    $GATEWAY_URL/admin/health"
    echo -e "  GET    $GATEWAY_URL/admin/sessions/count"
    echo -e "  GET    $GATEWAY_URL/admin/sessions/list"
    echo -e "  POST   $GATEWAY_URL/admin/sessions/cleanup"
    echo -e "  DELETE $GATEWAY_URL/admin/sessions/{sessionId}"
    echo -e "  GET    $GATEWAY_URL/admin/redis/keys[?pattern=*]"
    
    echo -e "\n${BLUE}Next Steps:${NC}"
    echo -e "  1. Login via OAuth2 to create sessions: $NGINX_URL/login"
    echo -e "  2. Check session count: $GATEWAY_URL/admin/sessions/count"
    echo -e "  3. List active sessions: $GATEWAY_URL/admin/sessions/list"
    echo -e "  4. Monitor Redis keys: $GATEWAY_URL/admin/redis/keys?pattern=spring:session:*"
}

# Error handling
set -e
trap 'print_error "Test script failed at line $LINENO"' ERR

# Run main function
main "$@"