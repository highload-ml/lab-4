package ru.itmo.highload_ml.tracking.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import ru.itmo.highload_ml.tracking.repository.RunOutbox;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true")
public class RunOutboxPublisher {
    private static final String TOPIC = "tracking.run-status.v1";

    private final RunOutbox outbox;
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    @Scheduled(fixedDelayString = "${app.outbox.delay:5s}")
    public Mono<Void> publish() {
        return Mono.defer(() -> outbox.pending().collectList().flatMapMany(Flux::fromIterable)
                .concatMap(event -> Mono.fromFuture(() -> kafka.send(TOPIC, event.runId().toString(),
                                json.writeValueAsString(event)))
                        .subscribeOn(Schedulers.boundedElastic())
                        .then(outbox.markPublished(event.eventId())), 1)
                .then()).doOnError(error -> log.warn("Run outbox publish failed: {}", error.getMessage()))
                .onErrorComplete();
    }
}
