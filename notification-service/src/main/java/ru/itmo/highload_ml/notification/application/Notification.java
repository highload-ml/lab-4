package ru.itmo.highload_ml.notification.application;

import java.time.Instant;
import java.util.UUID;

public record Notification(UUID eventId, String eventType, UUID projectId, UUID recipientId,
                           Instant occurredAt, String message) { }
