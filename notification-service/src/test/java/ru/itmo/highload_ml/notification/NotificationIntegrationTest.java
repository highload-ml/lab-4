package ru.itmo.highload_ml.notification;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startables;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificationIntegrationTest {
    private static final String RUNS = "tracking.run-status.v1";
    private static final String MODELS = "registry.model-promoted.v1";
    private static final String DLT = "notifications.dlt.v1";
    private static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-alpine");
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.1");

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry properties) throws Exception {
        Startables.deepStart(DB, KAFKA).join();
        try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(RUNS, 1, (short) 1), new NewTopic(MODELS, 1, (short) 1),
                    new NewTopic(DLT, 1, (short) 1))).all().get(20, TimeUnit.SECONDS);
        }
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
        properties.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @LocalServerPort int port;
    @Autowired KafkaTemplate<byte[], byte[]> kafka;
    @Autowired JsonMapper json;
    @Autowired JdbcClient db;
    @MockitoBean ReactiveJwtDecoder jwt;

    @Test
    void processesBothContractsDeduplicatesAndScopesToJwt() throws Exception {
        byte[] run = example("run-status-changed.json");
        byte[] model = example("model-promoted.json");
        var runEvent = json.readTree(run);
        var modelEvent = json.readTree(model);
        publish(RUNS, runEvent.path("runId").asString(), run);
        var duplicate = publish(RUNS, runEvent.path("runId").asString(), run);
        publish(MODELS, modelEvent.path("modelVersionId").asString(), model);

        waitForCommittedOffset(duplicate);
        var author = client("author", UUID.fromString(runEvent.path("recipientId").asString()));
        var reviewer = client("reviewer", UUID.fromString(modelEvent.path("recipientId").asString()));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            author.get().uri("/api/v1/notifications").exchange().expectStatus().isOk().expectBody()
                    .jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].eventType").isEqualTo("RunStatusChanged");
            reviewer.get().uri("/api/v1/notifications").exchange().expectStatus().isOk().expectBody()
                    .jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].eventType").isEqualTo("ModelPromoted");
        });
        client("unrelated", UUID.randomUUID()).get().uri("/api/v1/notifications").exchange()
                .expectStatus().isOk().expectBody().json("[]");
        client(null, null).get().uri("/api/v1/notifications").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void routesInvalidPayloadToDltWithOriginalDataAndHeaders() throws Exception {
        byte[] value = new byte[] { '{', (byte) 0xff };
        String key = UUID.randomUUID().toString();
        var sent = publish(RUNS, key, value);

        try (var consumer = new KafkaConsumer<>(Map.of("bootstrap.servers", KAFKA.getBootstrapServers(),
                "group.id", "dlt-check", "auto.offset.reset", "earliest"),
                new ByteArrayDeserializer(), new ByteArrayDeserializer())) {
            consumer.subscribe(List.of(DLT));
            ConsumerRecord<byte[], byte[]> result = null;
            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (result == null && System.nanoTime() < deadline) {
                for (var record : consumer.poll(Duration.ofMillis(300)).records(DLT)) {
                    if (key.equals(new String(record.key(), StandardCharsets.UTF_8))) result = record;
                }
            }
            assertThat(result).isNotNull();
            assertThat(result.value()).containsExactly(value);
            assertThat(header(result, KafkaHeaders.DLT_ORIGINAL_TOPIC)).isEqualTo(RUNS);
            assertThat(header(result, KafkaHeaders.DLT_EXCEPTION_MESSAGE)).contains("Malformed notification event");
            assertThat(result.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_PARTITION)).isNotNull();
            assertThat(result.headers().lastHeader(KafkaHeaders.DLT_ORIGINAL_OFFSET)).isNotNull();
        }
        waitForCommittedOffset(sent);
    }

    @Test
    void capsPageSizeAndPaginatesNewestFirst() {
        UUID recipient = UUID.randomUUID();
        db.sql("""
                INSERT INTO notifications (event_id, event_type, project_id, recipient_id, occurred_at, message)
                SELECT gen_random_uuid(), 'RunStatusChanged', gen_random_uuid(), :recipient,
                       now() + item * interval '1 second', item::text
                FROM generate_series(1, 55) AS item
                """).param("recipient", recipient).update();
        var client = client("pages", recipient);
        client.get().uri("/api/v1/notifications?size=99").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(50).jsonPath("$[0].message").isEqualTo("55");
        client.get().uri("/api/v1/notifications?page=1&size=50").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(5).jsonPath("$[0].message").isEqualTo("5");
        client.get().uri("/api/v1/notifications?page=-1").exchange().expectStatus().isBadRequest();
    }

    private static String header(ConsumerRecord<byte[], byte[]> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    private RecordMetadata publish(String topic, String key, byte[] payload) throws Exception {
        return kafka.send(topic, key.getBytes(StandardCharsets.UTF_8), payload).get(15, TimeUnit.SECONDS).getRecordMetadata();
    }

    private void waitForCommittedOffset(RecordMetadata sent) {
        var partition = new TopicPartition(sent.topic(), sent.partition());
        try (var admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                var offsets = admin.listConsumerGroupOffsets("notification-service")
                        .partitionsToOffsetAndMetadata().get(3, TimeUnit.SECONDS);
                assertThat(offsets).containsKey(partition);
                assertThat(offsets.get(partition).offset()).isGreaterThan(sent.offset());
            });
        }
    }

    private static byte[] example(String file) throws IOException {
        try (var input = NotificationIntegrationTest.class.getResourceAsStream("/event-examples/" + file)) {
            return input.readAllBytes();
        }
    }

    private WebTestClient client(String token, UUID subject) {
        var client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port);
        if (token != null) {
            when(jwt.decode(token)).thenReturn(Mono.just(Jwt.withTokenValue(token).header("alg", "RS256")
                    .subject(subject.toString()).claim("roles", List.of("ML_ENGINEER")).build()));
            client.defaultHeader("Authorization", "Bearer " + token);
        }
        return client.build();
    }
}
