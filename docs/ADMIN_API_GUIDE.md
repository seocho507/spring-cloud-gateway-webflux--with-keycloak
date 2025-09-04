# Gateway Admin API Guide

## Overview
This guide describes the admin APIs available for monitoring and managing the MSA Gateway application, particularly focusing on session management and Redis operations.

## Base URL
```
Local: http://localhost:8080/admin
Docker: http://localhost/admin (via Nginx)
```

## Security Configuration
- All admin endpoints are configured with `permitAll()` access
- No authentication required for development/testing purposes
- **Important**: In production, these endpoints should be secured with proper authentication and authorization

## Available Endpoints

### 1. Health Check

**GET** `/admin/health`

Returns basic health status of the admin API.

**Response Example:**
```json
{
  "status": "UP",
  "timestamp": "2025-09-01T12:00:00",
  "service": "Gateway Admin API"
}
```

### 2. Session Management

#### Get Active Session Count
**GET** `/admin/sessions/count`

Returns the number of active sessions in Redis.

**Response Example:**
```json
{
  "activeSessionCount": 5,
  "timestamp": "2025-09-01T12:00:00"
}
```

#### Get Active Sessions List
**GET** `/admin/sessions/list`

Returns detailed information about all active sessions.

**Response Example:**
```json
{
  "sessions": [
    {
      "sessionId": "session:12345",
      "userId": "user123",
      "createdAt": "2025-09-01T11:30:00",
      "lastAccessedAt": "2025-09-01T11:45:00",
      "attributes": {
        "principal": "user123@example.com",
        "authorities": ["USER"]
      }
    }
  ],
  "count": 1,
  "timestamp": "2025-09-01T12:00:00"
}
```

#### Cleanup Expired Sessions
**POST** `/admin/sessions/cleanup`

Manually triggers cleanup of expired sessions.

**Response Example:**
```json
{
  "cleanedSessions": 3,
  "timestamp": "2025-09-01T12:00:00",
  "message": "Expired sessions cleaned up successfully"
}
```

#### Delete Specific Session
**DELETE** `/admin/sessions/{sessionId}`

Deletes a specific session by ID.

**Parameters:**
- `sessionId` (path): The session ID to delete

**Response Example:**
```json
{
  "sessionId": "session:12345",
  "deleted": true,
  "timestamp": "2025-09-01T12:00:00",
  "message": "Session deleted successfully"
}
```

### 3. Redis Operations

#### Get Redis Information
**GET** `/admin/redis/info`

Returns Redis server information and statistics.

**Response Example:**
```json
{
  "redisInfo": {
    "redis_version": "7.0.0",
    "connected_clients": "2",
    "used_memory": "1048576",
    "uptime_in_seconds": "3600"
  },
  "timestamp": "2025-09-01T12:00:00"
}
```

#### Get Redis Keys
**GET** `/admin/redis/keys?pattern={pattern}`

Returns Redis keys matching the specified pattern.

**Parameters:**
- `pattern` (query, optional): Redis key pattern (default: "*")

**Response Example:**
```json
{
  "keys": [
    "spring:session:sessions:12345",
    "spring:session:sessions:67890",
    "user:session:mapping:user123"
  ],
  "count": 3,
  "pattern": "spring:session:*",
  "timestamp": "2025-09-01T12:00:00"
}
```

## Error Handling

All endpoints return consistent error responses when failures occur:

```json
{
  "error": "Failed to get session count",
  "message": "Connection to Redis failed",
  "timestamp": "2025-09-01T12:00:00"
}
```

HTTP Status Codes:
- `200 OK`: Successful operation
- `404 Not Found`: Resource not found (e.g., session not found)
- `500 Internal Server Error`: Server-side error

## Usage Examples

### Using curl

```bash
# Check admin API health
curl http://localhost:8080/admin/health

# Get active session count
curl http://localhost:8080/admin/sessions/count

# Get all active sessions
curl http://localhost:8080/admin/sessions/list

# Cleanup expired sessions
curl -X POST http://localhost:8080/admin/sessions/cleanup

# Delete a specific session
curl -X DELETE http://localhost:8080/admin/sessions/session:12345

# Get Redis info
curl http://localhost:8080/admin/redis/info

# Get Redis keys with pattern
curl "http://localhost:8080/admin/redis/keys?pattern=spring:session:*"
```

### Using HTTPie

```bash
# Check admin API health
http GET localhost:8080/admin/health

# Get active session count
http GET localhost:8080/admin/sessions/count

# Cleanup expired sessions
http POST localhost:8080/admin/sessions/cleanup

# Get Redis keys with pattern
http GET localhost:8080/admin/redis/keys pattern=="spring:session:*"
```

## Testing Session Functionality

### Step 1: Check Initial State
```bash
curl http://localhost:8080/admin/sessions/count
curl http://localhost:8080/admin/redis/keys?pattern=spring:session:*
```

### Step 2: Create Sessions by Logging In
1. Open browser and navigate to `http://localhost/login`
2. Login with OAuth2 (Google or Keycloak)
3. Check session count again

### Step 3: Monitor Sessions
```bash
# Check session count
curl http://localhost:8080/admin/sessions/count

# List all sessions
curl http://localhost:8080/admin/sessions/list

# Check Redis keys
curl http://localhost:8080/admin/redis/keys?pattern=spring:session:*
```

### Step 4: Cleanup and Management
```bash
# Cleanup expired sessions
curl -X POST http://localhost:8080/admin/sessions/cleanup

# Delete specific session (replace with actual session ID)
curl -X DELETE http://localhost:8080/admin/sessions/{sessionId}
```

## Security Considerations

### Development Environment
- Admin endpoints are currently accessible without authentication
- Suitable for local development and testing

### Production Environment
**⚠️ Important Security Recommendations:**

1. **Authentication Required**: Add authentication to admin endpoints
2. **IP Restrictions**: Limit access to admin endpoints by IP address
3. **HTTPS Only**: Ensure all admin traffic uses HTTPS
4. **Audit Logging**: Log all admin API access for security auditing
5. **Rate Limiting**: Implement rate limiting on admin endpoints

### Example Production Security Configuration

```java
@Configuration
public class AdminSecurityConfig {
    
    @Bean
    @Order(1)
    public SecurityWebFilterChain adminSecurityWebFilterChain(ServerHttpSecurity http) {
        return http
            .securityMatcher(ServerWebExchangeMatchers.pathMatchers("/admin/**"))
            .authorizeExchange(exchanges -> exchanges
                .pathMatchers("/admin/**").hasRole("ADMIN")
            )
            .httpBasic(Customizer.withDefaults())
            .build();
    }
}
```

## Monitoring Integration

These admin endpoints can be integrated with monitoring systems:

- **Prometheus**: Use `/admin/sessions/count` for session metrics
- **Grafana**: Create dashboards using admin API data
- **Health Checks**: Include admin health in overall system health monitoring
- **Alerting**: Set up alerts for high session counts or Redis issues

## Support

For issues or questions regarding the admin API:

1. Check the application logs: `docker-compose -f docker-compose-local.yml logs gateway`
2. Verify Redis connectivity: `/admin/redis/info`
3. Check session service health: `/admin/health`
4. Review the Gateway service logs for detailed error information