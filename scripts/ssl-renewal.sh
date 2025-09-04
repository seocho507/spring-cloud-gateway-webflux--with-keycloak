#!/bin/bash

# =============================================================================
# SSL Certificate Auto-Renewal Script for Let's Encrypt
# =============================================================================

set -e

COMPOSE_FILE="docker-compose-production.yml"
DOMAIN="your-domain.com"
EMAIL="your-email@domain.com"

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

log() {
    echo -e "${BLUE}[$(date +'%Y-%m-%d %H:%M:%S')]${NC} $1"
}

success() {
    echo -e "${GREEN}✅ $1${NC}"
}

warning() {
    echo -e "${YELLOW}⚠️  $1${NC}"
}

error() {
    echo -e "${RED}❌ $1${NC}"
}

# Function to get initial SSL certificate
get_initial_certificate() {
    log "Getting initial SSL certificate for $DOMAIN"
    
    # Start nginx without SSL first
    docker-compose -f $COMPOSE_FILE up -d nginx
    sleep 10
    
    # Get certificate using webroot method
    docker-compose -f $COMPOSE_FILE run --rm certbot certonly \
        --webroot \
        --webroot-path=/var/www/certbot \
        --email $EMAIL \
        --agree-tos \
        --no-eff-email \
        --force-renewal \
        -d $DOMAIN \
        -d www.$DOMAIN
    
    if [ $? -eq 0 ]; then
        success "Initial SSL certificate obtained successfully"
        # Restart nginx with SSL configuration
        docker-compose -f $COMPOSE_FILE restart nginx
    else
        error "Failed to obtain initial SSL certificate"
        exit 1
    fi
}

# Function to renew SSL certificate
renew_certificate() {
    log "Renewing SSL certificate for $DOMAIN"
    
    # Test renewal first (dry run)
    docker-compose -f $COMPOSE_FILE run --rm certbot renew --dry-run
    
    if [ $? -eq 0 ]; then
        log "Dry run successful, proceeding with actual renewal"
        
        # Perform actual renewal
        docker-compose -f $COMPOSE_FILE run --rm certbot renew --quiet
        
        if [ $? -eq 0 ]; then
            success "SSL certificate renewed successfully"
            
            # Reload nginx to use new certificate
            docker-compose -f $COMPOSE_FILE exec nginx nginx -s reload
            success "Nginx reloaded with new certificate"
            
            # Send notification (optional)
            send_notification "SSL certificate renewed successfully for $DOMAIN"
        else
            error "SSL certificate renewal failed"
            send_notification "SSL certificate renewal FAILED for $DOMAIN"
            exit 1
        fi
    else
        error "SSL certificate renewal dry run failed"
        exit 1
    fi
}

# Function to check certificate expiration
check_certificate_expiration() {
    log "Checking SSL certificate expiration for $DOMAIN"
    
    # Get certificate expiration date
    EXPIRY_DATE=$(docker-compose -f $COMPOSE_FILE run --rm certbot certificates 2>/dev/null | grep -A 2 "$DOMAIN" | grep "Expiry Date" | cut -d: -f2- | xargs)
    
    if [ ! -z "$EXPIRY_DATE" ]; then
        log "Certificate expires: $EXPIRY_DATE"
        
        # Calculate days until expiration
        EXPIRY_EPOCH=$(date -d "$EXPIRY_DATE" +%s)
        CURRENT_EPOCH=$(date +%s)
        DAYS_LEFT=$(( ($EXPIRY_EPOCH - $CURRENT_EPOCH) / 86400 ))
        
        log "Days until expiration: $DAYS_LEFT"
        
        if [ $DAYS_LEFT -le 30 ]; then
            warning "Certificate expires in $DAYS_LEFT days, renewal recommended"
            return 0
        elif [ $DAYS_LEFT -le 7 ]; then
            warning "Certificate expires in $DAYS_LEFT days, renewal URGENT!"
            return 0
        else
            success "Certificate is valid for $DAYS_LEFT more days"
            return 1
        fi
    else
        warning "Could not determine certificate expiration date"
        return 0
    fi
}

# Function to send notification (customize as needed)
send_notification() {
    local message="$1"
    log "Notification: $message"
    
    # Add your notification method here (email, Slack, Discord, etc.)
    # Example: curl -X POST -H 'Content-type: application/json' --data "{\"text\":\"$message\"}" YOUR_SLACK_WEBHOOK_URL
}

# Function to setup systemd timer for automatic renewal
setup_auto_renewal() {
    log "Setting up automatic SSL renewal"
    
    # Create systemd service file
    cat << EOF | sudo tee /etc/systemd/system/ssl-renewal.service > /dev/null
[Unit]
Description=Renew SSL certificates
After=docker.service
Requires=docker.service

[Service]
Type=oneshot
WorkingDirectory=$(pwd)
ExecStart=$(pwd)/scripts/ssl-renewal.sh --renew
User=$(whoami)
EOF

    # Create systemd timer file
    cat << EOF | sudo tee /etc/systemd/system/ssl-renewal.timer > /dev/null
[Unit]
Description=Renew SSL certificates twice daily
Requires=ssl-renewal.service

[Timer]
OnCalendar=*-*-* 00,12:00:00
Persistent=true

[Install]
WantedBy=timers.target
EOF

    # Enable and start timer
    sudo systemctl daemon-reload
    sudo systemctl enable ssl-renewal.timer
    sudo systemctl start ssl-renewal.timer
    
    success "Automatic SSL renewal setup completed"
    success "Certificates will be checked twice daily (00:00 and 12:00)"
    
    # Show timer status
    sudo systemctl status ssl-renewal.timer --no-pager
}

# Main execution logic
case "${1:-}" in
    --initial)
        get_initial_certificate
        ;;
    --renew)
        if check_certificate_expiration; then
            renew_certificate
        else
            success "Certificate renewal not needed yet"
        fi
        ;;
    --force-renew)
        renew_certificate
        ;;
    --check)
        check_certificate_expiration
        ;;
    --setup-auto)
        setup_auto_renewal
        ;;
    --help|*)
        cat << EOF
SSL Certificate Management Script

Usage:
  $0 --initial      Get initial SSL certificate
  $0 --renew        Renew certificate if needed (< 30 days)
  $0 --force-renew  Force certificate renewal
  $0 --check        Check certificate expiration
  $0 --setup-auto   Setup automatic renewal (systemd timer)
  $0 --help         Show this help message

Environment Variables:
  DOMAIN=your-domain.com
  EMAIL=your-email@domain.com

Examples:
  # First time setup
  $0 --initial
  
  # Setup automatic renewal
  $0 --setup-auto
  
  # Manual renewal check
  $0 --renew
  
  # Force renewal
  $0 --force-renew

Note: Make sure to update the DOMAIN and EMAIL variables in this script
      before running any commands.
EOF
        ;;
esac