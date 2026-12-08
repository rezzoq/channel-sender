package notificator.worker;

import notificator.common.Channel;
import notificator.common.NotificationEvent;
import notificator.common.NotificationResult;
import notificator.common.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final WebhookSender webhookSender;
    private final DeliveryAttemptRepository attempts;
    private final KafkaTemplate<String, NotificationResult> kafka;

    public NotificationListener(WebhookSender webhookSender,
                                DeliveryAttemptRepository attempts,
                                KafkaTemplate<String, NotificationResult> kafka) {
        this.webhookSender = webhookSender;
        this.attempts = attempts;
        this.kafka = kafka;
    }

    @KafkaListener(topics = Topics.NOTIFICATIONS)
    public void onEvent(NotificationEvent event) {
        if (event.channel() != Channel.WEBHOOK) {
            log.warn("Channel {} not supported yet, notification {}", event.channel(), event.notificationId());
            publishResult(event, false);
            return;
        }

        Instant startedAt = Instant.now();
        long t0 = System.nanoTime();
        var result = webhookSender.send(event.target(), event.payload());
        long durationMs = (System.nanoTime() - t0) / 1_000_000;

        attempts.save(new DeliveryAttempt(
                null,
                event.notificationId().toString(),
                event.tenantId().toString(),
                event.channel(),
                event.target(),
                startedAt,
                result.success(),
                result.statusCode(),
                result.error(),
                durationMs));

        if (result.success()) {
            log.info("Notification {} delivered, status {}", event.notificationId(), result.statusCode());
            publishResult(event, true);
            return;
        }

        log.warn("Notification {} attempt failed: status={}, error={}",
                event.notificationId(), result.statusCode(), result.error());

        if (!isRetryable(result)) {
            publishResult(event, false);   // повторять бессмысленно
            return;
        }

        // исключение = попробуй ещё
        throw new DeliveryFailedException("Delivery failed for notification " + event.notificationId());
    }

    private static boolean isRetryable(WebhookSender.Result r) {
        int code = r.statusCode();
        return code == 0 || code == 408 || code == 429 || code >= 500;
    }

    private void publishResult(NotificationEvent event, boolean success) {
        kafka.send(Topics.NOTIFICATION_RESULTS, event.notificationId().toString(),
                new NotificationResult(event.notificationId(), success));
    }
}