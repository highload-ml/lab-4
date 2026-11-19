package ru.itmo.highload_ml.notification.kafka;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.notification.application.Notification;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class NotificationEventDecoder {
    static final String RUN_TOPIC = "tracking.run-status.v1";
    static final String MODEL_TOPIC = "registry.model-promoted.v1";
    static final String DLT = "notifications.dlt.v1";

    private final JsonMapper json;

    Notification decode(ConsumerRecord<byte[], byte[]> record) {
        try {
            if (record.value() == null || record.key() == null) throw invalid("Missing key or value");
            JsonNode event = json.readTree(record.value());
            if (event == null || !event.isObject()) throw invalid("Expected a JSON object");
            var version = event.path("schemaVersion");
            if (!version.isIntegralNumber() || !version.canConvertToInt() || version.intValue() != 1) {
                throw invalid("Unsupported schemaVersion");
            }
            String type = text(event, "eventType");
            String time = text(event, "occurredAt");
            if (!time.endsWith("Z")) throw invalid("Expected occurredAt in UTC");
            String message = message(record.topic(), type, event, new String(record.key(), StandardCharsets.UTF_8));
            return new Notification(id(event, "eventId"), type, id(event, "projectId"), id(event, "recipientId"),
                    Instant.parse(time), message);
        } catch (JacksonException | DateTimeException | IllegalArgumentException error) {
            throw invalid("Malformed notification event");
        }
    }

    private static String message(String topic, String type, JsonNode event, String key) {
        if (RUN_TOPIC.equals(topic) && "RunStatusChanged".equals(type)) {
            UUID run = matchingId(event, "runId", key);
            return switch (text(event, "status")) {
                case "COMPLETED" -> "Run " + run + " completed";
                case "FAILED" -> "Run " + run + " failed";
                default -> throw invalid("Unsupported run status");
            };
        }
        if (MODEL_TOPIC.equals(topic) && "ModelPromoted".equals(type)) {
            return "Model version " + matchingId(event, "modelVersionId", key) + " promoted to production";
        }
        throw invalid("Unexpected eventType for topic");
    }

    private static UUID matchingId(JsonNode event, String field, String key) {
        UUID id = id(event, field);
        if (!id.toString().equalsIgnoreCase(key)) throw invalid("Kafka key does not match " + field);
        return id;
    }

    private static UUID id(JsonNode event, String field) {
        String value = text(event, field);
        UUID id = UUID.fromString(value);
        if (!id.toString().equalsIgnoreCase(value)) throw invalid("Invalid UUID in " + field);
        return id;
    }

    private static String text(JsonNode event, String name) {
        var value = event.path(name);
        if (!value.isTextual() || value.asString().isBlank()) throw invalid("Missing or invalid " + name);
        return value.asString();
    }

    private static InvalidEvent invalid(String reason) {
        return new InvalidEvent(reason);
    }

    static final class InvalidEvent extends RuntimeException {
        InvalidEvent(String reason) {
            super(reason);
        }
    }
}
