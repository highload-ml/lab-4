package ru.itmo.highload_ml.registry.messaging;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RegistryOutbox implements ru.itmo.highload_ml.registry.application.PromotionEvents {
    private final JdbcClient db;

    public void append(UUID projectId, UUID actorId, UUID modelVersionId, Instant at) {
        db.sql("""
                INSERT INTO model_promoted_outbox (event_id, project_id, recipient_id, model_version_id, occurred_at)
                VALUES (:event, :project, :recipient, :version, :at)
                """).param("event", UUID.randomUUID()).param("project", projectId).param("recipient", actorId)
                .param("version", modelVersionId).param("at", at.atOffset(ZoneOffset.UTC)).update();
    }

    public List<ModelPromoted> pending() {
        return db.sql("""
                SELECT event_id, project_id, recipient_id, model_version_id, occurred_at
                FROM model_promoted_outbox WHERE published_at IS NULL ORDER BY occurred_at, event_id LIMIT 50
                """).query((row, i) -> new ModelPromoted(row.getObject("event_id", UUID.class), "ModelPromoted", 1,
                        row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                        row.getObject("project_id", UUID.class), row.getObject("recipient_id", UUID.class),
                        row.getObject("model_version_id", UUID.class))).list();
    }

    public void markPublished(UUID eventId) {
        db.sql("UPDATE model_promoted_outbox SET published_at = now() WHERE event_id = :id AND published_at IS NULL")
                .param("id", eventId).update();
    }

    public record ModelPromoted(UUID eventId, String eventType, int schemaVersion, Instant occurredAt,
                                UUID projectId, UUID recipientId, UUID modelVersionId) { }
}
