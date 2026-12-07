package notificator.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
public class IdempotencyStore {
    public static final String PENDING = "PENDING";

    private final StringRedisTemplate redis;

    public IdempotencyStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Пусто, если ключ мы заняли первыми. Иначе значение: PENDING или id уведомления. */
    public Optional<String> claim(UUID tenantId, String key) {
        String redisKey = redisKey(tenantId, key);
        Boolean claimed = redis.opsForValue().setIfAbsent(redisKey, PENDING, Duration.ofMinutes(1));
        if (Boolean.TRUE.equals(claimed)) {
            return Optional.empty();
        }
        String value = redis.opsForValue().get(redisKey);
        return Optional.of(value != null ? value : PENDING);
    }

    public void complete(UUID tenantId, String key, UUID notificationId) {
        redis.opsForValue().set(redisKey(tenantId, key), notificationId.toString(), Duration.ofHours(24));
    }

    public void release(UUID tenantId, String key) {
        redis.delete(redisKey(tenantId, key));
    }

    private static String redisKey(UUID tenantId, String key) {
        return "idem:" + tenantId + ":" + key;
    }
}