package notificator.common;

import java.util.UUID;

public record NotificationResult(UUID notificationId, boolean success) {}