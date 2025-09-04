#!/bin/bash

# =============================================================================
# MSA Gateway Local Environment Stop Script
# =============================================================================

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m' # No Color

COMPOSE_FILE="docker-compose-local.yml"

print_header() {
    echo -e "${CYAN}========================================${NC}"
    echo -e "${CYAN}  Stopping MSA Local Environment${NC}"
    echo -e "${CYAN}========================================${NC}"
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

# Main execution
print_header

echo -e "${YELLOW}Stopping all services...${NC}"
docker-compose -f $COMPOSE_FILE down --remove-orphans

if [ $? -eq 0 ]; then
    print_success "All services stopped successfully!"
else
    print_error "Error occurred while stopping services"
    exit 1
fi

# Ask about removing volumes
echo ""
read -p "Do you want to remove data volumes (database, logs)? (y/N): " -n 1 -r
echo ""

if [[ $REPLY =~ ^[Yy]$ ]]; then
    echo -e "${RED}Removing data volumes...${NC}"
    docker-compose -f $COMPOSE_FILE down -v
    
    if [ $? -eq 0 ]; then
        print_success "Volumes removed successfully!"
    else
        print_error "Error occurred while removing volumes"
    fi
else
    print_warning "Data volumes preserved"
fi

# Clean up unused Docker resources
echo ""
read -p "Do you want to clean up unused Docker resources? (y/N): " -n 1 -r
echo ""

if [[ $REPLY =~ ^[Yy]$ ]]; then
    echo -e "${YELLOW}Cleaning up unused Docker resources...${NC}"
    docker system prune -f
    print_success "Docker cleanup completed!"
fi

echo ""
echo -e "${GREEN}Environment cleanup completed!${NC}"
echo -e "${YELLOW}To restart: ./scripts/local-test.sh${NC}"