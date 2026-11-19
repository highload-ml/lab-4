package ru.itmo.highload_ml.notification.api;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import ru.itmo.highload_ml.notification.application.Notifications;

@RestController
@RequiredArgsConstructor
class NotificationController {
    private final Notifications notifications;

    @GetMapping("/api/v1/notifications")
    @Operation(summary = "List the current user's notifications", description = "Newest first, maximum 50 items")
    Flux<NotificationResponse> list(@RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size, @AuthenticationPrincipal Jwt jwt) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination");
        }
        UUID recipient = UUID.fromString(jwt.getSubject());
        return Mono.fromCallable(() -> notifications.list(recipient, page, Math.min(size, 50)))
                .subscribeOn(Schedulers.boundedElastic())
                .flatMapMany(Flux::fromIterable)
                .map(item -> new NotificationResponse(item.eventId(), item.eventType(), item.projectId(),
                        item.occurredAt(), item.message()));
    }

    record NotificationResponse(UUID eventId, String eventType, UUID projectId, Instant occurredAt, String message) { }
}
