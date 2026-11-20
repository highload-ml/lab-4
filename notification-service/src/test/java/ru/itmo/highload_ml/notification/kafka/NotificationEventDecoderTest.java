package ru.itmo.highload_ml.notification.kafka;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationEventDecoderTest {
    private static final String RUN_ID = "15501828-faa3-4af6-9499-ef912c193c5a";
    private static final String EVENT = """
            {"eventId":"ace14a66-a7a3-4ca4-9175-4b7c883ee877","eventType":"RunStatusChanged",
             "schemaVersion":1,"occurredAt":"2026-11-19T12:00:00Z",
             "projectId":"347ffb26-8054-4ed9-8bfd-da68c1de0fa2","recipientId":"7b8e66f4-f46e-4b64-88ab-585305d303be",
             "runId":"15501828-faa3-4af6-9499-ef912c193c5a","status":"COMPLETED"}
            """;

    private final NotificationEventDecoder decoder = new NotificationEventDecoder(JsonMapper.builder().build());

    @Test
    void decodesRunAndAddressedRecipient() {
        var result = decoder.decode(record(NotificationEventDecoder.RUN_TOPIC, RUN_ID, EVENT));
        assertThat(result.recipientId()).isEqualTo(UUID.fromString("7b8e66f4-f46e-4b64-88ab-585305d303be"));
        assertThat(result.occurredAt()).isEqualTo(Instant.parse("2026-11-19T12:00:00Z"));
        assertThat(result.message()).isEqualTo("Run " + RUN_ID + " completed");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CREATED", "STARTED", ""})
    void rejectsInvalidRunStatus(String status) {
        assertThatThrownBy(() -> decoder.decode(record(NotificationEventDecoder.RUN_TOPIC, RUN_ID,
                EVENT.replace("COMPLETED", status)))).isInstanceOf(NotificationEventDecoder.InvalidEvent.class);
    }

    @Test
    void rejectsMismatchedTopicKeyMalformedTimeAndMissingValue() {
        assertThatThrownBy(() -> decoder.decode(record(NotificationEventDecoder.MODEL_TOPIC, RUN_ID, EVENT)))
                .hasMessageContaining("eventType");
        assertThatThrownBy(() -> decoder.decode(record(NotificationEventDecoder.RUN_TOPIC, "unknown", EVENT)))
                .hasMessageContaining("Kafka key");
        assertThatThrownBy(() -> decoder.decode(record(NotificationEventDecoder.RUN_TOPIC, RUN_ID,
                EVENT.replace("2026-11-19T12:00:00Z", "2026-11-19T12:00:00+02:00"))))
                .hasMessageContaining("UTC");
        assertThatThrownBy(() -> decoder.decode(new ConsumerRecord<>(NotificationEventDecoder.RUN_TOPIC, 0, 0,
                RUN_ID.getBytes(StandardCharsets.UTF_8), null))).hasMessageContaining("Missing key or value");
    }

    private static ConsumerRecord<byte[], byte[]> record(String topic, String key, String value) {
        return new ConsumerRecord<>(topic, 0, 0, key.getBytes(StandardCharsets.UTF_8),
                value.getBytes(StandardCharsets.UTF_8));
    }
}
