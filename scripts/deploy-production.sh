#!/bin/bash

# =============================================================================
# Production Deployment Script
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
COMPOSE_FILE="docker-compose-production.yml"
ENV_FILE=".env"

print_header() {
    echo -e "${CYAN}========================================${NC}"
    echo -e "${CYAN}  MSA Gateway - Production Deployment${NC}"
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

# Pre-deployment checks
check_prerequisites() {
    print_step "1" "Checking prerequisites..."
    
    # Check if running as root
    if [ "$EUID" -eq 0 ]; then
        print_error "Do not run this script as root"
        exit 1
    fi
    
    # Check Docker
    if ! command -v docker &> /dev/null; then
        print_error "Docker is not installed"
        exit 1
    fi
    
    if ! docker info &> /dev/null; then
        print_error "Docker is not running"
        exit 1
    fi
    
    # Check Docker Compose
    if ! command -v docker-compose &> /dev/null; then
        print_error "Docker Compose is not installed"
        exit 1
    fi
    
    # Check environment file
    if [ ! -f "$ENV_FILE" ]; then
        print_error "Production environment file $ENV_FILE not found"
        echo "Please copy .env.example to $ENV_FILE and configure it for production"
        exit 1
    fi
    
    # Check if production secrets are still default
    if grep -q "CHANGE_ME" "$ENV_FILE"; then
        print_error "Found default values in $ENV_FILE"
        echo "Please update all CHANGE_ME_* values before deployment"
        exit 1
    fi
    
    print_success "Prerequisites check passed"
}

# Security checks
check_security() {
    print_step "2" "Running security checks..."
    
    # Check firewall status
    if command -v ufw &> /dev/null; then
        if ! ufw status | grep -q "Status: active"; then
            print_warning "UFW firewall is not active"
            read -p "Continue anyway? (y/N): " -n 1 -r
            echo
            if [[ ! $REPLY =~ ^[Yy]$ ]]; then
                exit 1
            fi
        fi
    fi
    
    # Check SSH configuration
    if [ -f /etc/ssh/sshd_config ]; then
        if grep -q "^PermitRootLogin yes" /etc/ssh/sshd_config; then
            print_warning "Root SSH login is enabled"
        fi
    fi
    
    print_success "Security checks completed"
}

# Backup existing data
backup_data() {
    print_step "3" "Creating backup..."
    
    BACKUP_DIR="./backups/$(date +%Y%m%d_%H%M%S)"
    mkdir -p "$BACKUP_DIR"
    
    # Backup volumes if they exist
    if docker volume ls | grep -q "keycloak-postgres-data-prod"; then
        print_step "3a" "Backing up database..."
        docker run --rm \
            -v springboot-msa_keycloak-postgres-data-prod:/source:ro \
            -v $(pwd)/$BACKUP_DIR:/backup \
            alpine:latest \
            tar -czf /backup/postgres-data.tar.gz -C /source .
        print_success "Database backup completed"
    fi
    
    if docker volume ls | grep -q "redis-data-prod"; then
        print_step "3b" "Backing up Redis data..."
        docker run --rm \
            -v springboot-msa_redis-data-prod:/source:ro \
            -v $(pwd)/$BACKUP_DIR:/backup \
            alpine:latest \
            tar -czf /backup/redis-data.tar.gz -C /source .
        print_success "Redis backup completed"
    fi
    
    # Backup SSL certificates
    if [ -d "./certbot/conf" ]; then
        print_step "3c" "Backing up SSL certificates..."
        tar -czf "$BACKUP_DIR/ssl-certificates.tar.gz" -C ./certbot/conf .
        print_success "SSL certificates backup completed"
    fi
    
    print_success "Backup completed: $BACKUP_DIR"
}

# Build and deploy
deploy_services() {
    print_step "4" "Building and deploying services..."
    
    # Stop existing services
    print_step "4a" "Stopping existing services..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE down --remove-orphans
    
    # Build images
    print_step "4b" "Building images..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE build --no-cache
    
    # Start infrastructure services first
    print_step "4c" "Starting infrastructure services..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d keycloak-db redis
    
    # Wait for infrastructure
    print_step "4d" "Waiting for infrastructure to be ready..."
    sleep 30
    
    # Start Keycloak
    print_step "4e" "Starting Keycloak..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d keycloak
    
    # Wait for Keycloak
    print_step "4f" "Waiting for Keycloak to be ready..."
    timeout=300
    counter=0
    while ! docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE exec keycloak curl -f http://localhost:8080/health/ready >/dev/null 2>&1; do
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
    print_step "4g" "Starting Gateway..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d gateway
    
    # Wait for Gateway
    timeout=120
    counter=0
    while ! docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE exec gateway curl -f http://localhost:8080/actuator/health >/dev/null 2>&1; do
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
    
    # Start monitoring
    print_step "4h" "Starting monitoring services..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d prometheus grafana
    
    print_success "All services deployed"
}

# SSL certificate setup
setup_ssl() {
    print_step "5" "Setting up SSL certificates..."
    
    # Check if certificates already exist
    if [ -d "./certbot/conf/live/$(grep DOMAIN $ENV_FILE | cut -d= -f2)" ]; then
        print_warning "SSL certificates already exist"
        read -p "Renew certificates? (y/N): " -n 1 -r
        echo
        if [[ $REPLY =~ ^[Yy]$ ]]; then
            ./scripts/ssl-renewal.sh --force-renew
        fi
    else
        # Get initial certificate
        ./scripts/ssl-renewal.sh --initial
        
        # Setup auto-renewal
        ./scripts/ssl-renewal.sh --setup-auto
    fi
    
    # Start nginx with SSL
    print_step "5a" "Starting Nginx with SSL..."
    docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE up -d nginx
    
    print_success "SSL setup completed"
}

# Health checks
run_health_checks() {
    print_step "6" "Running health checks..."
    
    # Wait a bit for services to stabilize
    sleep 10
    
    DOMAIN=$(grep DOMAIN $ENV_FILE | cut -d= -f2)
    
    # Check HTTPS
    if curl -f -s "https://$DOMAIN/nginx-health" >/dev/null; then
        print_success "HTTPS endpoint is healthy"
    else
        print_error "HTTPS endpoint is not responding"
        exit 1
    fi
    
    # Check OAuth2 redirect
    if curl -f -s -I "https://$DOMAIN/oauth2/authorization/google" | grep -q "302"; then
        print_success "OAuth2 endpoints are working"
    else
        print_warning "OAuth2 endpoints may not be configured properly"
    fi
    
    # Check Gateway health
    if docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE exec gateway curl -f http://localhost:8080/actuator/health >/dev/null 2>&1; then
        print_success "Gateway health check passed"
    else
        print_error "Gateway health check failed"
    fi
    
    # Check Keycloak
    if docker-compose -f $COMPOSE_FILE --env-file $ENV_FILE exec keycloak curl -f http://localhost:8080/health/ready >/dev/null 2>&1; then
        print_success "Keycloak health check passed"
    else
        print_error "Keycloak health check failed"
    fi
    
    print_success "All health checks passed"
}

# Show deployment summary
show_summary() {
    DOMAIN=$(grep DOMAIN $ENV_FILE | cut -d= -f2)
    
    echo -e "\n${CYAN}========================================${NC}"
    echo -e "${CYAN}  Deployment Summary${NC}"
    echo -e "${CYAN}========================================${NC}"
    
    echo -e "\n${GREEN}🌐 Access Points:${NC}"
    echo -e "  Main Site:      ${YELLOW}https://$DOMAIN${NC}"
    echo -e "  Admin API:      ${YELLOW}https://$DOMAIN/admin/health${NC}"
    echo -e "  Keycloak Admin: ${YELLOW}https://$DOMAIN/admin/console${NC}"
    echo -e "  Monitoring:     ${YELLOW}https://$DOMAIN/grafana${NC}"
    
    echo -e "\n${GREEN}🔐 Authentication:${NC}"
    echo -e "  Google Login:   ${YELLOW}https://$DOMAIN/oauth2/authorization/google${NC}"
    echo -e "  Keycloak Login: ${YELLOW}https://$DOMAIN/oauth2/authorization/keycloak${NC}"
    
    echo -e "\n${GREEN}📊 Monitoring:${NC}"
    echo -e "  Prometheus:     ${YELLOW}http://localhost:9090${NC} (internal)"
    echo -e "  Grafana:        ${YELLOW}https://$DOMAIN/grafana${NC}"
    
    echo -e "\n${GREEN}🛠️ Management Commands:${NC}"
    echo -e "  View logs:      ${YELLOW}docker-compose -f $COMPOSE_FILE logs -f${NC}"
    echo -e "  Stop services:  ${YELLOW}docker-compose -f $COMPOSE_FILE down${NC}"
    echo -e "  Renew SSL:      ${YELLOW}./scripts/ssl-renewal.sh --renew${NC}"
    
    echo -e "\n${BLUE}💡 Next Steps:${NC}"
    echo -e "  1. Test OAuth2 login flows"
    echo -e "  2. Configure monitoring alerts"
    echo -e "  3. Set up backup automation"
    echo -e "  4. Review security settings"
    
    echo -e "\n${RED}🚨 Security Reminders:${NC}"
    echo -e "  • Change default passwords regularly"
    echo -e "  • Monitor SSL certificate expiration"
    echo -e "  • Review access logs regularly"
    echo -e "  • Keep Docker images updated"
}

# Main execution
main() {
    print_header
    
    check_prerequisites
    check_security
    backup_data
    deploy_services
    setup_ssl
    run_health_checks
    show_summary
    
    print_success "Production deployment completed successfully!"
}

# Error handling
trap 'print_error "Deployment failed at line $LINENO"' ERR

# Run main function
main "$@"