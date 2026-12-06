package notificator.worker;

import notificator.common.Channel;
import notificator.common.NotificationEvent;
import notificator.common.Topics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    private final WebhookSender webhookSender;

    public NotificationListener(WebhookSender webhookSender) {
        this.webhookSender = webhookSender;
    }

    @KafkaListener(topics = Topics.NOTIFICATIONS)
    public void onEvent(NotificationEvent event) {
        if (event.channel() != Channel.WEBHOOK) {
            log.warn("Channel {} not supported yet, notification {}", event.channel(), event.notificationId());
            return;
        }

        var result = webhookSender.send(event.target(), event.payload());
        if (result.success()) {
            log.info("Notification {} delivered, status {}", event.notificationId(), result.statusCode());
        } else {
            log.warn("Notification {} failed: status={}, error={}",
                    event.notificationId(), result.statusCode(), result.error());
        }
    }
}