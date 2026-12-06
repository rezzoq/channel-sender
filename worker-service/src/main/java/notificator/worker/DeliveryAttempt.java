package notificator.worker;

import notificator.common.Channel;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document("delivery_attempts")
public record DeliveryAttempt(
        @Id String id,
        String notificationId,
        String tenantId,
        Channel channel,
        String target,
        Instant attemptedAt,
        boolean success,
        int statusCode,
        String error,
        long durationMs) {}