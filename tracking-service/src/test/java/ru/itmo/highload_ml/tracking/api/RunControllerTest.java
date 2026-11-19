package ru.itmo.highload_ml.tracking.api;
import java.time.Instant;
import java.util.UUID;
import static ru.itmo.highload_ml.tracking.TestActor.ACTOR;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.tracking.service.RunService;
import ru.itmo.highload_ml.tracking.api.dto.*;
import ru.itmo.highload_ml.tracking.model.RunStatus;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
@org.springframework.boot.webflux.test.autoconfigure.WebFluxTest(RunController.class)
@org.springframework.context.annotation.Import({ru.itmo.highload_ml.tracking.security.SecurityConfig.class, TrackingPagination.class})
class RunControllerTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean RunService service;
    @org.springframework.beans.factory.annotation.Autowired WebTestClient http;
    UUID experiment = UUID.randomUUID(), id = UUID.randomUUID();
    RunResponse run = new RunResponse(id, experiment, UUID.randomUUID(), "run", RunStatus.CREATED, Instant.now(), null, null);
    @BeforeEach void setup() {
        http = http.mutate().defaultHeader("Authorization", ACTOR.getAuthorization()).build();
    }
    @Test void exposesHasNextAndNeverLeaksExtraRow() {
        when(service.findAll(eq(experiment), any(), any())).thenReturn(Flux.just(run, run, run));
        http.get().uri("/api/v1/experiments/{id}/runs?size=2", experiment).exchange().expectStatus().isOk()
                .expectHeader().valueEquals("X-Has-Next", "true")
                .expectHeader().doesNotExist("X-Total-Count").expectBody().jsonPath("$.length()").isEqualTo(2);
    }
    @Test void duplicateStorageErrorsAreSafeConflicts() {
        when(service.getById(eq(id), any())).thenReturn(Mono.error(new org.springframework.dao.DuplicateKeyException("secret constraint")));
        http.get().uri("/api/v1/runs/{id}", id).exchange().expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.detail").isEqualTo("A record with these values already exists");
    }
    @Test void otherStorageErrorsRemainServerErrors() {
        when(service.getById(eq(id), any())).thenReturn(Mono.error(new org.springframework.dao.DataIntegrityViolationException("secret constraint")));
        http.get().uri("/api/v1/runs/{id}", id).exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.detail").isEqualTo("An unexpected error occurred");
    }
    @Test void unexpectedErrorsAreSanitized() {
        when(service.getById(eq(id), any())).thenReturn(Mono.error(new IllegalStateException("secret database password")));
        http.get().uri("/api/v1/runs/{id}", id).exchange().expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.detail").isEqualTo("An unexpected error occurred");
    }
    @Test void validationIncludesFieldErrors() {
        http.post().uri("/api/v1/experiments/{id}/runs", experiment).bodyValue(java.util.Map.of("name", " "))
                .exchange().expectStatus().isBadRequest().expectBody().jsonPath("$.validationErrors.name").exists();
        verifyNoInteractions(service);
    }
    @Test void createsResourceWithLocation() {
        when(service.create(eq(experiment), any(), any())).thenReturn(Mono.just(run));
        http.post().uri("/api/v1/experiments/{id}/runs", experiment).bodyValue(new CreateRunRequest("run"))
                .exchange().expectStatus().isCreated().expectHeader().valueEquals("Location", "/api/v1/runs/" + id);
    }
    @Test void rejectsInvalidPageBeforeCallingService() {
        http.get().uri("/api/v1/experiments/{id}/runs?page=-1", experiment).exchange().expectStatus().isBadRequest();
        verifyNoInteractions(service);
    }
}
