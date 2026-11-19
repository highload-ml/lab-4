package ru.itmo.highload_ml.files.storage;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.port.ProjectAccess;

@Component
class HttpProjectAccess implements ProjectAccess {
    private final WebClient client;

    HttpProjectAccess(@LoadBalanced WebClient.Builder discovered,
                      @Value("${app.project-service.url:}") String endpoint) {
        client = endpoint.isBlank() ? discovered.baseUrl("http://project-service").build()
                : WebClient.create(endpoint);
    }

    @Override
    public Mono<Void> require(UUID projectId, String permission, String authorization) {
        return client.get().uri(uri -> uri.path("/internal/projects/{projectId}/access")
                        .queryParam("permission", permission).build(projectId))
                .header("Authorization", authorization).retrieve().toBodilessEntity()
                .timeout(Duration.ofSeconds(7))
                .onErrorMap(error -> error instanceof WebClientException || error instanceof TimeoutException,
                        this::translate).then();
    }

    private ResponseStatusException translate(Throwable error) {
        return switch (error) {
            case WebClientResponseException.Unauthorized ignored -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
            case WebClientResponseException.Forbidden ignored -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            case WebClientResponseException.NotFound ignored -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found");
            default -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Project service is unavailable");
        };
    }

    @Configuration(proxyBeanMethods = false)
    static class Clients {
        @Bean
        @LoadBalanced
        WebClient.Builder projectWebClient() {
            return WebClient.builder();
        }
    }
}
