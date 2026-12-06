package notificator.listener;

import notificator.common.NotificationResult;
import notificator.common.Topics;
import notificator.service.NotificationService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class NotificationResultListener {
    private final NotificationService service;

    public NotificationResultListener(NotificationService service) {
        this.service = service;
    }

    @KafkaListener(topics = Topics.NOTIFICATION_RESULTS)
    public void onResult(NotificationResult result) {
        service.applyResult(result.notificationId(), result.success());
    }
}