package ru.itmo.highload_ml.tracking;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import ru.itmo.highload_ml.tracking.api.*;
import ru.itmo.highload_ml.tracking.service.*;
import ru.itmo.highload_ml.tracking.security.SecurityConfig;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@WebFluxTest({RunController.class, MetricController.class, ArtifactController.class, InternalArtifactController.class})
@Import({SecurityConfig.class, TrackingPagination.class})
class SecurityHttpTest {
    @Autowired WebTestClient http;
    @MockitoBean RunService runs;
    @MockitoBean MetricService metrics;
    @MockitoBean ArtifactService artifacts;
    final UUID user = UUID.randomUUID();
    final String path = "/api/v1/runs/00000000-0000-0000-0000-000000000001";

    @Test void validatesRealSignaturesAndClaimsOnDirectServiceRequests() {
        http.get().uri(path).header("X-Role", "SUPERVISOR").exchange().expectStatus().isUnauthorized()
                .expectHeader().valueEquals("WWW-Authenticate", "Bearer");
        String valid = TestTokens.token(user, "ML_ENGINEER");
        String[] parts = valid.split("\\.");
        parts[2] = (parts[2].startsWith("A") ? "B" : "A") + parts[2].substring(1);
        for (String token : List.of("invalid", String.join(".", parts),
                TestTokens.token(user, "ML_ENGINEER", "wrong", "highload-ml-api", Instant.now().plusSeconds(60)),
                TestTokens.token(user, "ML_ENGINEER", "highload-ml", "wrong", Instant.now().plusSeconds(60)),
                TestTokens.token(user, "ML_ENGINEER", "highload-ml", "highload-ml-api", Instant.now().minusSeconds(1)),
                TestTokens.token(user, "UNKNOWN"))) {
            http.get().uri(path).header("Authorization", "Bearer " + token).exchange().expectStatus().isUnauthorized()
                    .expectHeader().contentTypeCompatibleWith("application/problem+json")
                    .expectBody().jsonPath("$.status").isEqualTo(401);
        }
        when(runs.getById(any(), any())).thenReturn(reactor.core.publisher.Mono.error(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND)));
        http.get().uri(path).header("Authorization", "Bearer " + valid).exchange().expectStatus().isNotFound();
    }

    @Test void protectsInternalApiAndActuator() {
        http.get().uri("/internal/artifacts/" + user).exchange().expectStatus().isUnauthorized();
        http.get().uri("/actuator/info").header("Authorization", "Bearer " + TestTokens.token(user, "SUPERVISOR"))
                .exchange().expectStatus().isForbidden().expectBody().jsonPath("$.status").isEqualTo(403);
    }
}
