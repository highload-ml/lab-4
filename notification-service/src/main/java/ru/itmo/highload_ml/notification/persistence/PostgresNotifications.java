package ru.itmo.highload_ml.notification.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.notification.application.Notification;
import ru.itmo.highload_ml.notification.application.Notifications;

@Repository
@RequiredArgsConstructor
class PostgresNotifications implements Notifications.Store {
    private final JdbcClient db;

    @Override
    @Transactional
    public void insertIfAbsent(Notification notification) {
        db.sql("""
                INSERT INTO notifications (event_id, event_type, project_id, recipient_id, occurred_at, message)
                VALUES (:id, :type, :project, :recipient, :at, :message)
                ON CONFLICT (event_id) DO NOTHING
                """).param("id", notification.eventId()).param("type", notification.eventType())
                .param("project", notification.projectId()).param("recipient", notification.recipientId())
                .param("at", notification.occurredAt().atOffset(ZoneOffset.UTC)).param("message", notification.message())
                .update();
    }

    @Override
    public List<Notification> findByRecipient(UUID recipientId, long offset, int limit) {
        return db.sql("""
                SELECT event_id, event_type, project_id, recipient_id, occurred_at, message
                FROM notifications WHERE recipient_id = :recipient
                ORDER BY occurred_at DESC, event_id DESC LIMIT :limit OFFSET :offset
                """).param("recipient", recipientId).param("limit", limit).param("offset", offset)
                .query((row, i) -> new Notification(row.getObject("event_id", UUID.class), row.getString("event_type"),
                        row.getObject("project_id", UUID.class), recipientId,
                        row.getObject("occurred_at", OffsetDateTime.class).toInstant(), row.getString("message")))
                .list();
    }
}
