package ru.itmo.highload_ml.tracking.repository;

import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.tracking.model.Run;
import ru.itmo.highload_ml.tracking.model.RunStatus;

@Repository
@RequiredArgsConstructor
public class RunOutbox {
    private final DatabaseClient db;

    public Mono<Void> append(UUID projectId, Run run, Instant occurredAt) {
        return db.sql("""
                INSERT INTO run_outbox (event_id, project_id, recipient_id, run_id, status, occurred_at)
                VALUES (:id, :project, :recipient, :run, :status, :occurred)
                """).bind("id", UUID.randomUUID()).bind("project", projectId)
                .bind("recipient", run.getAuthorId()).bind("run", run.getId())
                .bind("status", run.getStatus().name()).bind("occurred", occurredAt)
                .fetch().rowsUpdated().then();
    }

    public Flux<RunStatusChanged> pending() {
        return db.sql("""
                SELECT * FROM run_outbox WHERE published_at IS NULL
                ORDER BY occurred_at, event_id LIMIT 50
                """).map(row -> new RunStatusChanged(row.get("event_id", UUID.class),
                        "RunStatusChanged", 1, row.get("occurred_at", Instant.class),
                        row.get("project_id", UUID.class), row.get("recipient_id", UUID.class),
                        row.get("run_id", UUID.class), RunStatus.valueOf(row.get("status", String.class)))).all();
    }

    public Mono<Void> markPublished(UUID eventId) {
        return db.sql("UPDATE run_outbox SET published_at = now() WHERE event_id = :id AND published_at IS NULL")
                .bind("id", eventId).fetch().rowsUpdated().then();
    }

    public record RunStatusChanged(UUID eventId, String eventType, int schemaVersion, Instant occurredAt,
                                   UUID projectId, UUID recipientId, UUID runId, RunStatus status) { }
}
