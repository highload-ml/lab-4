package ru.itmo.highload_ml.registry.application;

import java.time.Instant;
import java.util.UUID;

/** Records a promotion in the same transaction as the version change. */
public interface PromotionEvents {
    void append(UUID projectId, UUID recipientId, UUID versionId, Instant occurredAt);
}
