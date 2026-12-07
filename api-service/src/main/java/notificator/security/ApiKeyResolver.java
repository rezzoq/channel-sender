package notificator.security;

import notificator.models.ApiKey;
import notificator.repository.ApiKeyRepository;
import notificator.util.KeyHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
public class ApiKeyResolver {
    private static final Logger log = LoggerFactory.getLogger(ApiKeyResolver.class);
    private static final String PREFIX = "apikey:";

    private final ApiKeyRepository apiKeys;
    private final StringRedisTemplate redis;
    private final Duration ttl;

    public ApiKeyResolver(ApiKeyRepository apiKeys,
                          StringRedisTemplate redis,
                          @Value("${app.api-key-cache-ttl-seconds:300}") long ttlSeconds) {
        this.apiKeys = apiKeys;
        this.redis = redis;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    public Optional<UUID> resolve(String rawKey) {
        String hash = KeyHasher.sha256(rawKey);
        String cacheKey = PREFIX + hash;

        try {
            String cached = redis.opsForValue().get(cacheKey);
            if (cached != null) {
                return Optional.of(UUID.fromString(cached));
            }
        } catch (RuntimeException e) {
            log.warn("Redis unavailable, falling back to database", e);
        }

        Optional<UUID> tenantId = apiKeys.findByKeyHashAndRevokedAtIsNull(hash).map(ApiKey::getTenantId);

        tenantId.ifPresent(id -> {
            try {
                redis.opsForValue().set(cacheKey, id.toString(), ttl);
            } catch (RuntimeException e) {
                log.warn("Could not cache api key", e);
            }
        });
        return tenantId;
    }
}