package notificator.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public class RateLimitFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final StringRedisTemplate redis;
    private final int limitPerMinute;

    public RateLimitFilter(StringRedisTemplate redis, int limitPerMinute) {
        this.redis = redis;
        this.limitPerMinute = limitPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && "/notifications".equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UUID tenantId) {
            long now = Instant.now().getEpochSecond();
            String key = "ratelimit:" + tenantId + ":" + (now / 60);
            try {
                Long count = redis.opsForValue().increment(key);
                if (count != null && count == 1) {
                    redis.expire(key, Duration.ofSeconds(90));
                }
                if (count != null && count > limitPerMinute) {
                    response.setStatus(429);
                    response.setHeader("Retry-After", String.valueOf(60 - (now % 60)));
                    response.setContentType("application/json");
                    response.getWriter().write("{\"error\":\"rate limit exceeded\"}");
                    return;
                }
            } catch (RuntimeException e) {
                log.warn("Rate limiter unavailable, letting request through", e);
            }
        }
        chain.doFilter(request, response);
    }
}