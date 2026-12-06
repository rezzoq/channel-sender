package notificator.service;

import notificator.common.Channel;
import notificator.common.NotificationEvent;
import notificator.common.Topics;
import notificator.models.Notification;
import notificator.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;
    private final KafkaTemplate<String, NotificationEvent> kafka;

    public NotificationService(NotificationRepository repository,
                               KafkaTemplate<String, NotificationEvent> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    public record Accepted(UUID id, Notification.Status status) {}

    public record View(UUID id, Channel channel, String target,
                       Notification.Status status, Instant createdAt) {}

    public Accepted create(UUID tenantId, Channel channel, String target, String payload) {
        Notification n = repository.save(new Notification(tenantId, channel, target, payload));
        kafka.send(Topics.NOTIFICATIONS, tenantId.toString(),
                new NotificationEvent(n.getId(), tenantId, channel, target, payload));

        return new Accepted(n.getId(), n.getStatus());
    }

    public View get(UUID tenantId, UUID id) {
        Notification n = repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        return new View(n.getId(), n.getChannel(), n.getTarget(), n.getStatus(), n.getCreatedAt());
    }

    @Transactional
    public void applyResult(UUID notificationId, boolean success) {
        repository.findById(notificationId).ifPresentOrElse(
                n -> n.complete(success),
                () -> log.warn("Result for unknown notification {}", notificationId));
    }
}