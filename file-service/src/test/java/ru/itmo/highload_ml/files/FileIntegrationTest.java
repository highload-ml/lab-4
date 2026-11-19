package ru.itmo.highload_ml.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.utility.DockerImageName;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.FileService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@Tag("integration")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FileIntegrationTest {
    private static final int MIB = 1024 * 1024;
    private static final UUID PROJECT = UUID.randomUUID();
    private static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:17-alpine");
    private static final GenericContainer<?> S3 = new GenericContainer<>(
            DockerImageName.parse("chrislusf/seaweedfs:4.53")).withExposedPorts(8333)
            .withCommand("mini", "-dir=/data")
            .withEnv("AWS_ACCESS_KEY_ID", "integration")
            .withEnv("AWS_SECRET_ACCESS_KEY", "integration-secret")
            .withEnv("S3_BUCKET", "ml-artifacts")
            .waitingFor(Wait.forHttp("/").forStatusCode(403));
    private static final HttpServer PROJECTS = projectServer();

    static {
        System.setProperty("aws.accessKeyId", "integration");
        System.setProperty("aws.secretAccessKey", "integration-secret");
        Startables.deepStart(DB, S3).join();
    }

    @LocalServerPort int port;
    @Autowired DatabaseClient db;
    @Autowired FileService files;
    @MockitoBean ReactiveJwtDecoder jwt;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.r2dbc.url", () -> "r2dbc:postgresql://" + DB.getHost() + ":"
                + DB.getMappedPort(5432) + "/" + DB.getDatabaseName());
        properties.add("spring.r2dbc.username", DB::getUsername);
        properties.add("spring.r2dbc.password", DB::getPassword);
        properties.add("spring.liquibase.url", DB::getJdbcUrl);
        properties.add("spring.liquibase.user", DB::getUsername);
        properties.add("spring.liquibase.password", DB::getPassword);
        properties.add("app.s3.endpoint", () -> "http://" + S3.getHost() + ":" + S3.getMappedPort(8333));
        properties.add("app.project-service.url", () -> "http://127.0.0.1:" + PROJECTS.getAddress().getPort());
    }

    @AfterAll
    static void stopProjectStub() {
        PROJECTS.stop(0);
    }

    @Test
    void streamsMultipartAndDownloads() {
        byte[] content = new byte[9 * MIB + 13];
        java.util.concurrent.ThreadLocalRandom.current().nextBytes(content);
        var client = client("engineer");
        var file = upload(client, PROJECT, content).expectStatus().isCreated()
                .expectBody(Uploaded.class).returnResult().getResponseBody();
        assertThat(file.sizeBytes()).isEqualTo(content.length);

        client.get().uri(path(PROJECT) + "/" + file.fileId() + "/content").exchange()
                .expectStatus().isOk().expectHeader().exists("Content-Disposition")
                .expectBody(byte[].class).isEqualTo(content);
        client.get().uri("/internal/projects/{project}/files/{file}", PROJECT, file.fileId()).exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.sizeBytes").isEqualTo(content.length);
        client.get().uri(path(UUID.randomUUID()) + "/" + file.fileId() + "/content")
                .exchange().expectStatus().isNotFound();
        client("denied").get().uri(path(PROJECT) + "/" + file.fileId() + "/content")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void validatesMultipartAndAuthentication() {
        UUID project = UUID.randomUUID();
        upload(client(null), project, new byte[1]).expectStatus().isUnauthorized();
        upload(client("denied"), project, new byte[1]).expectStatus().isForbidden();
        var body = new MultipartBodyBuilder();
        body.part("file", new byte[1], MediaType.APPLICATION_OCTET_STREAM).filename("model.bin");
        body.part("extra", "unexpected");
        client("engineer").post().uri(path(project)).body(BodyInserters.fromMultipartData(body.build()))
                .exchange().expectStatus().isBadRequest();
    }

    @Test
    void cancelsOversizedMultipartAndCleansPendingRow() {
        UUID project = UUID.randomUUID();
        upload(client("engineer"), project, new byte[13 * MIB]).expectStatus().isEqualTo(413);
        UUID id = db.sql("UPDATE files SET created_at = now() - interval '1 hour' WHERE project_id = :project RETURNING id")
                .bind("project", project).map(row -> row.get("id", UUID.class)).one().block(Duration.ofSeconds(8));
        assertThat(id).isNotNull();
        client("engineer").get().uri(path(project) + "/" + id + "/content").exchange().expectStatus().isNotFound();
        files.cleanInterruptedUploads().block(Duration.ofSeconds(15));
        assertThat(db.sql("SELECT id FROM files WHERE id = :id").bind("id", id)
                .fetch().one().block(Duration.ofSeconds(8))).isNull();
    }

    private WebTestClient.ResponseSpec upload(WebTestClient client, UUID project, byte[] content) {
        var body = new MultipartBodyBuilder();
        body.part("file", content, MediaType.APPLICATION_OCTET_STREAM).filename("model.bin");
        return client.post().uri(path(project)).body(BodyInserters.fromMultipartData(body.build())).exchange();
    }

    private WebTestClient client(String token) {
        var client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(16 * MIB))
                .responseTimeout(Duration.ofSeconds(35));
        if (token != null) {
            when(jwt.decode(token)).thenReturn(Mono.just(Jwt.withTokenValue(token).header("alg", "RS256")
                    .subject(PROJECT.toString()).claim("roles", List.of("ML_ENGINEER")).build()));
            client.defaultHeader("Authorization", "Bearer " + token);
        }
        return client.build();
    }

    private static String path(UUID project) {
        return "/api/v1/projects/" + project + "/files";
    }

    private static HttpServer projectServer() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/internal/projects/", request -> {
                String authorization = request.getRequestHeaders().getFirst("Authorization");
                request.sendResponseHeaders("Bearer engineer".equals(authorization) ? 204 : 403, -1);
                request.close();
            });
            server.start();
            return server;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    record Uploaded(UUID fileId, long sizeBytes) { }
}
