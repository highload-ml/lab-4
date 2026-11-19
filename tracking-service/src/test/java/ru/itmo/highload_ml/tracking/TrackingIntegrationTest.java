package ru.itmo.highload_ml.tracking;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import ru.itmo.highload_ml.tracking.messaging.RunOutboxPublisher;
import tools.jackson.databind.json.JsonMapper;
import static ru.itmo.highload_ml.tracking.TestActor.ACTOR;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import ru.itmo.highload_ml.tracking.port.ProjectAccess;
import ru.itmo.highload_ml.tracking.model.*;
import ru.itmo.highload_ml.tracking.api.dto.*;
import ru.itmo.highload_ml.tracking.repository.*;
import ru.itmo.highload_ml.tracking.service.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class TrackingIntegrationTest extends BaseIntegrationTest {
    private static final UUID PROJECT = UUID.randomUUID();
    private static final String RUN_EVENTS = "tracking.run-status.v1";
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.1.1");
    static { KAFKA.start(); }

    @DynamicPropertySource
    static void kafka(DynamicPropertyRegistry properties) {
        properties.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }
    @LocalServerPort int port;
    @Autowired RunRepository runs;
    @Autowired MetricRepository metrics;
    @Autowired ArtifactRepository artifacts;
    @Autowired RunService runService;
    @Autowired MetricService metricService;
    @Autowired ArtifactService artifactService;
    @Autowired DatabaseClient db;
    @MockitoBean ProjectAccess projects;
    @MockitoBean ru.itmo.highload_ml.tracking.port.FileMetadata files;
    @Autowired RunOutbox outbox;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    WebTestClient http;
    UUID experiment = UUID.randomUUID();
    UUID author = UUID.randomUUID();
    @BeforeEach void prepare() {
        db.sql("TRUNCATE metrics, artifacts, runs, run_outbox").then().block(Duration.ofSeconds(10));
        when(projects.requireExperiment(any(), any(), anyBoolean(), any())).thenReturn(Mono.just(PROJECT));
        http = WebTestClient.bindToServer().defaultHeader("Authorization", ACTOR.getAuthorization()).baseUrl("http://localhost:" + port).responseTimeout(Duration.ofSeconds(10)).build();
    }
    RunResponse create() { return runService.create(experiment, new CreateRunRequest("run"), ACTOR).block(Duration.ofSeconds(10)); }
    RunResponse running() { RunResponse run = create(); return runService.start(run.id(), ACTOR).block(Duration.ofSeconds(10)); }
    CreateMetricRequest metric(String name, long step) { return new CreateMetricRequest(name, new BigDecimal("0.12345678"), step); }

    @Test void registersReadyFileAndPreservesRemoteProjectScope() {
        var run = running();
        UUID file = UUID.randomUUID();
        when(files.size(eq(PROJECT), eq(file), any())).thenReturn(Mono.just(123L));
        http.post().uri("/api/v1/runs/{id}/artifacts", run.id())
                .bodyValue(Map.of("name", "model", "type", "MODEL", "fileId", file))
                .exchange().expectStatus().isCreated().expectBody()
                .jsonPath("$.fileId").isEqualTo(file.toString()).jsonPath("$.sizeBytes").isEqualTo(123);
        http.post().uri("/api/v1/runs/{id}/artifacts", run.id())
                .bodyValue(Map.of("name", "model", "type", "MODEL", "fileId", file, "path", "external"))
                .exchange().expectStatus().isBadRequest();

        when(files.size(eq(PROJECT), eq(file), any())).thenReturn(Mono.error(
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND)));
        http.post().uri("/api/v1/runs/{id}/artifacts", run.id())
                .bodyValue(Map.of("name", "foreign", "type", "MODEL", "fileId", file))
                .exchange().expectStatus().isNotFound();
        assertThat(artifacts.countByRunId(run.id()).block()).isEqualTo(1);
    }

    @Test void concurrentTerminalTransitionsProduceOneOutboxEvent() {
        var run = running();
        assertThat(outbox.pending().count().block()).isZero();
        var results = reactor.core.publisher.Flux.merge(
                runService.complete(run.id(), ACTOR).map(RunResponse::status)
                        .onErrorReturn(ru.itmo.highload_ml.tracking.exception.InvalidRunStateTransitionException.class, RunStatus.RUNNING),
                runService.fail(run.id(), ACTOR).map(RunResponse::status)
                        .onErrorReturn(ru.itmo.highload_ml.tracking.exception.InvalidRunStateTransitionException.class, RunStatus.RUNNING))
                .collectList().block(Duration.ofSeconds(10));
        var event = outbox.pending().single().block(Duration.ofSeconds(10));
        assertThat(results).containsExactlyInAnyOrder(RunStatus.RUNNING, event.status());
        assertThat(event.runId()).isEqualTo(run.id());
        assertThat(event.projectId()).isEqualTo(PROJECT);
        assertThat(event.recipientId()).isEqualTo(ACTOR.getId());
    }

    @Test void failedOutboxInsertRollsBackRunStatus() {
        var run = running();
        db.sql("""
                INSERT INTO run_outbox (event_id, project_id, recipient_id, run_id, status, occurred_at)
                VALUES (gen_random_uuid(), :project, :author, :run, 'COMPLETED', now())
                """).bind("project", PROJECT).bind("author", ACTOR.getId()).bind("run", run.id()).then().block();
        StepVerifier.create(runService.complete(run.id(), ACTOR)).expectError().verify();
        assertThat(runs.findById(run.id()).block().getStatus()).isEqualTo(RunStatus.RUNNING);
    }

    @Test
    @SuppressWarnings("unchecked")
    void retainsFailedKafkaSendAndPublishesSameEventOnRetry() throws Exception {
        var run = running();
        runService.fail(run.id(), ACTOR).block(Duration.ofSeconds(10));
        var event = outbox.pending().single().block(Duration.ofSeconds(5));

        KafkaTemplate<String, String> unavailable = mock(KafkaTemplate.class);
        when(unavailable.send(eq(RUN_EVENTS), eq(run.id().toString()), anyString())).thenReturn(
                CompletableFuture.failedFuture(new IllegalStateException("Kafka unavailable")));
        new RunOutboxPublisher(outbox, unavailable, json).publish().block(Duration.ofSeconds(5));
        assertThat(outbox.pending().single().block(Duration.ofSeconds(5))).isEqualTo(event);

        try (Admin admin = Admin.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(RUN_EVENTS, 1, (short) 1))).all().get(10, TimeUnit.SECONDS);
        }
        new RunOutboxPublisher(outbox, kafka, json).publish().block(Duration.ofSeconds(15));
        assertThat(outbox.pending().count().block(Duration.ofSeconds(5))).isZero();

        try (var consumer = new KafkaConsumer<>(Map.of("bootstrap.servers", KAFKA.getBootstrapServers(),
                "group.id", "outbox-test", "auto.offset.reset", "earliest"),
                new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(RUN_EVENTS));
            org.apache.kafka.clients.consumer.ConsumerRecord<String, String> record = null;
            long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            while (record == null && System.nanoTime() < deadline) {
                var records = consumer.poll(Duration.ofMillis(300)).records(RUN_EVENTS).iterator();
                if (records.hasNext()) record = records.next();
            }
            assertThat(record).isNotNull();
            assertThat(record.key()).isEqualTo(run.id().toString());
            var payload = json.readTree(record.value());
            assertThat(payload.path("eventId").asString()).isEqualTo(event.eventId().toString());
            assertThat(payload.path("occurredAt").asString()).isEqualTo(event.occurredAt().toString());
            assertThat(payload.path("eventType").asString()).isEqualTo("RunStatusChanged");
            assertThat(payload.path("schemaVersion").asInt()).isEqualTo(1);
            assertThat(payload.path("status").asString()).isEqualTo("FAILED");
        }
    }

    @Test void completeHttpLifecycleAndInternalLookup() {
        var created = http.post().uri("/api/v1/experiments/{id}/runs", experiment)
                .bodyValue(new CreateRunRequest("baseline")).exchange().expectStatus().isCreated()
                .expectHeader().exists("Location").expectBody(RunResponse.class).returnResult().getResponseBody();
        assertThat(created).isNotNull();
        String runPath = "/api/v1/runs/" + created.id();
        http.post().uri(runPath + "/start").exchange().expectStatus().isOk().expectBody().jsonPath("$.status").isEqualTo("RUNNING");
        var savedMetric = http.post().uri(runPath + "/metrics").bodyValue(metric("loss", 0)).exchange()
                .expectStatus().isCreated().expectHeader().exists("Location").expectBody(MetricResponse.class).returnResult().getResponseBody();
        http.get().uri(runPath + "/metrics/" + savedMetric.id()).exchange().expectStatus().isOk();
        var savedArtifact = http.post().uri(runPath + "/artifacts")
                .bodyValue(new CreateArtifactRequest("model", ArtifactType.MODEL, "local/model.bin", 42L, null))
                .exchange().expectStatus().isCreated().expectHeader().exists("Location")
                .expectBody(ArtifactResponse.class).returnResult().getResponseBody();
        http.get().uri(runPath + "/artifacts/" + savedArtifact.id()).exchange().expectStatus().isOk();
        http.get().uri(runPath + "/artifacts?size=1").exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Total-Count", "1").expectBody().jsonPath("$.length()").isEqualTo(1);
        http.post().uri(runPath + "/complete").exchange().expectStatus().isOk();
        http.get().uri("/internal/artifacts/" + savedArtifact.id()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.runStatus").isEqualTo("COMPLETED").jsonPath("$.experimentId").isEqualTo(experiment.toString());
        http.post().uri(runPath + "/metrics").bodyValue(metric("loss", 1)).exchange().expectStatus().isEqualTo(422);
        http.post().uri(runPath + "/artifacts").bodyValue(new CreateArtifactRequest("other", ArtifactType.OTHER, "a", 1L, null))
                .exchange().expectStatus().isEqualTo(422);
        http.post().uri(runPath + "/start").exchange().expectStatus().isEqualTo(422);
        http.get().uri(runPath).exchange().expectStatus().isOk().expectBody().jsonPath("$.status").isEqualTo("COMPLETED");
    }
    @Test void duplicateInBatchRollsBackEarlierInsertAndEmitsNoPartialResponse() {
        var run = running();
        http.post().uri("/api/v1/runs/{id}/metrics/batch", run.id())
                .bodyValue(new CreateMetricsRequest(List.of(metric("loss", 0), metric("loss", 0))))
                .exchange().expectStatus().isEqualTo(409).expectBody().jsonPath("$.status").isEqualTo(409);
        assertThat(metrics.countByRunId(run.id()).block()).isZero();
    }
    @Test void successfulBatchAndClassicPagination() {
        var run = running();
        var batch = java.util.stream.IntStream.range(0, 60).mapToObj(i -> metric("loss", i)).toList();
        http.post().uri("/api/v1/runs/{id}/metrics/batch", run.id()).bodyValue(new CreateMetricsRequest(batch))
                .exchange().expectStatus().isCreated().expectBody().jsonPath("$.length()").isEqualTo(60);
        http.get().uri("/api/v1/runs/{id}/metrics?size=100", run.id()).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Total-Count", "60").expectBody().jsonPath("$.length()").isEqualTo(50)
                .jsonPath("$[0].step").isEqualTo(0).jsonPath("$[49].step").isEqualTo(49);
        http.get().uri("/api/v1/runs/{id}/metrics?size=50&page=1", run.id()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(10)
                .jsonPath("$[0].step").isEqualTo(50).jsonPath("$[9].step").isEqualTo(59);
    }
    @Test void pagesHaveNoOverlapEvenWhenTimestampsMatch() {
        for (int i = 0; i < 3; i++) create();
        db.sql("UPDATE runs SET created_at = '2026-01-01T00:00:00Z'").then().block();
        var older = create();
        db.sql("UPDATE runs SET created_at = '2025-12-31T00:00:00Z' WHERE id = :id")
                .bind("id", older.id()).then().block();
        var first = http.get().uri("/api/v1/experiments/{id}/runs?size=2", experiment).exchange()
                .expectStatus().isOk().expectHeader().doesNotExist("X-Total-Count")
                .expectHeader().valueEquals("X-Has-Next", "true").expectBodyList(RunResponse.class).returnResult();
        assertThat(first.getResponseBody()).hasSize(2);
        var second = http.get().uri("/api/v1/experiments/{id}/runs?size=2&page=1", experiment).exchange()
                .expectStatus().isOk().expectHeader().valueEquals("X-Has-Next", "false")
                .expectBodyList(RunResponse.class).returnResult();
        assertThat(second.getResponseBody()).hasSize(2).doesNotContainAnyElementsOf(first.getResponseBody());
        assertThat(second.getResponseBody().get(1).id()).isEqualTo(older.id());
    }
    @Test void runPagesAreScopedAndCappedWithoutTotalCount() {
        for (int i = 0; i < 52; i++) create();
        runs.save(new Run(UUID.randomUUID(), author, "another experiment")).block();
        http.get().uri("/api/v1/experiments/{id}/runs?size=100", experiment).exchange().expectStatus().isOk()
                .expectHeader().doesNotExist("X-Total-Count").expectHeader().valueEquals("X-Has-Next", "true")
                .expectBody().jsonPath("$.length()").isEqualTo(50);
        http.get().uri("/api/v1/experiments/{id}/runs?size=100&page=1", experiment).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Has-Next", "false").expectBody().jsonPath("$.length()").isEqualTo(2);
        http.get().uri("/api/v1/experiments/{id}/runs?size=50&page=2", experiment).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Has-Next", "false").expectBody().json("[]");
    }
    @Test void repeatedStartIsRejected() {
        var run = create();
        runService.start(run.id(), ACTOR).block(Duration.ofSeconds(10));
        reactor.test.StepVerifier.create(runService.start(run.id(), ACTOR))
                .expectError(ru.itmo.highload_ml.tracking.exception.InvalidRunStateTransitionException.class).verify();
    }
    @Test void completedRunRejectsMetricBatch() {
        var run = running();
        runService.complete(run.id(), ACTOR).block(Duration.ofSeconds(10));
        var request = new CreateMetricsRequest(List.of(metric("loss", 0)));
        reactor.test.StepVerifier.create(metricService.logBatch(run.id(), request, ACTOR))
                .expectError(ru.itmo.highload_ml.tracking.exception.RunNotRunningException.class).verify();
        assertThat(metrics.countByRunId(run.id()).block()).isZero();
    }
    @Test void uniqueArtifactAndScopedReads() {
        var run = running();
        var request = new CreateArtifactRequest("model", ArtifactType.MODEL, "a", 1L, null);
        var saved = artifactService.register(run.id(), request, ACTOR).block();
        http.post().uri("/api/v1/runs/{id}/artifacts", run.id()).bodyValue(request).exchange().expectStatus().isEqualTo(409);
        artifactService.register(run.id(), new CreateArtifactRequest("second-model", ArtifactType.MODEL, "b", 2L, null), ACTOR).block();
        http.get().uri("/api/v1/runs/{id}/artifacts?size=1&page=0", run.id()).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Total-Count", "2").expectBody().jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].name").isEqualTo("model");
        http.get().uri("/api/v1/runs/{id}/artifacts?size=1&page=1", run.id()).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.length()").isEqualTo(1).jsonPath("$[0].name").isEqualTo("second-model");
        var other = create();
        http.get().uri("/api/v1/runs/{r}/artifacts/{a}", other.id(), saved.id()).exchange().expectStatus().isNotFound();
        http.get().uri("/internal/artifacts/{id}", UUID.randomUUID()).exchange().expectStatus().isNotFound();
    }
    @Test void inputValidationAndNotFoundStayProblemDetails() {
        var run = create();
        String path = "/api/v1/runs/" + run.id();
        http.post().uri("/api/v1/experiments/{id}/runs", experiment).bodyValue(Map.of("name", " ")).exchange()
                .expectStatus().isBadRequest().expectBody().jsonPath("$.validationErrors.name").exists();
        http.post().uri(path + "/metrics").bodyValue(Map.of("name", "loss", "value", "999999999999", "step", -1))
                .exchange().expectStatus().isBadRequest();
        http.post().uri(path + "/metrics/batch").bodyValue(Map.of("metrics", List.of())).exchange().expectStatus().isBadRequest();
        http.post().uri(path + "/metrics/batch").bodyValue(Map.of("metrics", java.util.Arrays.asList((Object) null)))
                .header("Content-Type", "application/json").exchange().expectStatus().isBadRequest();
        http.get().uri(path + "/metrics?page=-1").exchange().expectStatus().isBadRequest();
        http.get().uri(path + "/artifacts?size=0").exchange().expectStatus().isBadRequest();
        http.get().uri("/api/v1/experiments/{id}/runs?page=-1", experiment).exchange().expectStatus().isBadRequest();
        http.get().uri("/api/v1/runs/{id}", UUID.randomUUID()).exchange().expectStatus().isNotFound();
        http.get().uri("/api/v1/runs/not-a-uuid").exchange().expectStatus().isBadRequest();
    }
    @Test void schemaEnforcesLocalForeignKeysChecksAndStringEnums() {
        var run = running();
        assertThat(db.sql("SELECT status FROM runs WHERE id = :id").bind("id", run.id()).map(row -> row.get("status", String.class)).one().block())
                .isEqualTo("RUNNING");
        StepVerifier.create(db.sql("UPDATE runs SET status = 'BROKEN' WHERE id = :id").bind("id", run.id()).then()).expectError().verify();
        StepVerifier.create(metrics.save(new Metric(UUID.randomUUID(), "loss", BigDecimal.ONE, 0))).expectError().verify();
        StepVerifier.create(artifacts.save(new Artifact(run.id(), "bad", ArtifactType.MODEL, "a", -1))).expectError().verify();
    }
    @Test void openApiContainsTrackingRoutesButNotInternalRoutes() {
        http.get().uri("/v3/api-docs").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.paths['/api/v1/runs/{runId}/metrics/batch']").exists()
                .jsonPath("$.paths['/internal/artifacts/{id}']").doesNotExist();
    }
    @Test void failedProjectCheckCreatesNothing() {
        when(projects.requireExperiment(any(), any(), anyBoolean(), any())).thenReturn(Mono.error(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "Project service unavailable")));
        http.post().uri("/api/v1/experiments/{id}/runs", experiment).bodyValue(new CreateRunRequest("run"))
                .exchange().expectStatus().isEqualTo(503);
        assertThat(runs.count().block()).isZero();
    }
    @Test void rolesOwnershipAndMembershipDenialsNeverWrite() {
        UUID engineer = UUID.randomUUID();
        var ownerHttp = http.mutate().defaultHeader("Authorization", "Bearer " + TestTokens.token(engineer, "ML_ENGINEER")).build();
        var reviewerHttp = http.mutate().defaultHeader("Authorization", "Bearer " + TestTokens.token(UUID.randomUUID(), "REVIEWER")).build();
        var otherHttp = http.mutate().defaultHeader("Authorization", "Bearer " + TestTokens.token(UUID.randomUUID(), "ML_ENGINEER")).build();
        var created = ownerHttp.post().uri("/api/v1/experiments/{id}/runs", experiment)
                .bodyValue(Map.of("name", "owned", "authorId", UUID.randomUUID()))
                .exchange().expectStatus().isCreated().expectBody(RunResponse.class).returnResult().getResponseBody();
        assertThat(created.authorId()).isEqualTo(engineer);
        String path = "/api/v1/runs/" + created.id();
        for (WebTestClient denied : List.of(reviewerHttp, otherHttp)) {
            for (String action : List.of("start", "complete", "fail"))
                denied.post().uri(path + "/" + action).exchange().expectStatus().isForbidden();
            denied.post().uri(path + "/metrics").bodyValue(metric("loss", 0)).exchange().expectStatus().isForbidden();
            denied.post().uri(path + "/metrics/batch").bodyValue(new CreateMetricsRequest(List.of(metric("loss", 0))))
                    .exchange().expectStatus().isForbidden();
            denied.post().uri(path + "/artifacts").bodyValue(new CreateArtifactRequest("model", ArtifactType.MODEL, "a", 1L, null))
                    .exchange().expectStatus().isForbidden();
        }
        reviewerHttp.post().uri("/api/v1/experiments/{id}/runs", experiment)
                .bodyValue(new CreateRunRequest("forbidden")).exchange().expectStatus().isForbidden();
        assertThat(runs.findById(created.id()).block().getStatus()).isEqualTo(RunStatus.CREATED);
        assertThat(metrics.count().block()).isZero();
        assertThat(artifacts.count().block()).isZero();
        ownerHttp.post().uri(path + "/start").exchange().expectStatus().isOk();
        when(projects.requireExperiment(any(), eq("WRITE"), anyBoolean(), any())).thenReturn(Mono.error(
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN)));
        ownerHttp.post().uri(path + "/metrics").bodyValue(metric("loss", 0)).exchange().expectStatus().isForbidden();
        when(projects.requireExperiment(any(), eq("READ"), anyBoolean(), any())).thenReturn(Mono.error(
                new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN)));
        for (String resource : List.of("", "/metrics", "/artifacts"))
            ownerHttp.get().uri(path + resource).exchange().expectStatus().isForbidden();
        ownerHttp.get().uri("/api/v1/experiments/{id}/runs", experiment).exchange().expectStatus().isForbidden();
        assertThat(metrics.count().block()).isZero();
    }
}
