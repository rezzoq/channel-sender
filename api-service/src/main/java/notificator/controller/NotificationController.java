package notificator.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import notificator.common.Channel;
import notificator.service.IdempotencyStore;
import notificator.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/notifications")
public class NotificationController {
    private final NotificationService service;
    private final IdempotencyStore idempotency;

    public NotificationController(NotificationService service, IdempotencyStore idempotency) {
        this.service = service;
        this.idempotency = idempotency;
    }

    public record CreateNotificationRequest(
            @NotNull Channel channel,
            @NotBlank String target,
            @NotBlank String payload) {}

    @PostMapping
    public ResponseEntity<?> create(@AuthenticationPrincipal UUID tenantId,
                                    @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                    @Valid @RequestBody CreateNotificationRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return ResponseEntity.accepted()
                    .body(service.create(tenantId, request.channel(), request.target(), request.payload()));
        }

        Optional<String> existing = idempotency.claim(tenantId, idempotencyKey);
        if (existing.isPresent()) {
            if (IdempotencyStore.PENDING.equals(existing.get())) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of("error", "request with this Idempotency-Key is still in progress"));
            }
            var view = service.get(tenantId, UUID.fromString(existing.get()));
            return ResponseEntity.accepted()
                    .header("Idempotent-Replayed", "true")
                    .body(new NotificationService.Accepted(view.id(), view.status()));
        }

        try {
            var accepted = service.create(tenantId, request.channel(), request.target(), request.payload());
            idempotency.complete(tenantId, idempotencyKey, accepted.id());
            return ResponseEntity.accepted().body(accepted);
        } catch (RuntimeException e) {
            idempotency.release(tenantId, idempotencyKey);
            throw e;
        }
    }

    @GetMapping("/{id}")
    public NotificationService.View get(@AuthenticationPrincipal UUID tenantId,
                                        @PathVariable UUID id) {
        return service.get(tenantId, id);
    }
}