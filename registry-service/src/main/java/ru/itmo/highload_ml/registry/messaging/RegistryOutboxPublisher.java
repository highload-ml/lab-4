package ru.itmo.highload_ml.registry.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.registry-outbox.enabled", havingValue = "true")
public class RegistryOutboxPublisher {
    private static final String TOPIC = "registry.model-promoted.v1";

    private final RegistryOutbox outbox;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    @Scheduled(fixedDelayString = "${app.registry-outbox.delay:5s}")
    public void publish() {
        try {
            for (var event : outbox.pending()) {
                kafka.send(TOPIC, event.modelVersionId().toString(), json.writeValueAsString(event)).join();
                outbox.markPublished(event.eventId());
            }
        } catch (RuntimeException error) {
            log.warn("Model promotion outbox publish failed: {}", error.getMessage());
        }
    }
}
