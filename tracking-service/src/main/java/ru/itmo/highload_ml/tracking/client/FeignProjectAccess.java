package ru.itmo.highload_ml.tracking.client;

import java.util.UUID;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import ru.itmo.highload_ml.security.Actor;
import ru.itmo.highload_ml.tracking.port.ProjectAccess;

@Component
@RequiredArgsConstructor
public class FeignProjectAccess implements ProjectAccess {
    private final ProjectClient client;

    public Mono<UUID> requireExperiment(UUID experimentId, String permission, boolean active, Actor actor) {
        return Mono.fromCallable(() -> {
            var experiment = client.experiment(experimentId, actor.getAuthorization());
            if (!"READ".equals(permission)) client.checkAccess(experiment.projectId(), permission, actor.getAuthorization());
            if (active && !experiment.active()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Experiment not found");
            return experiment.projectId();
        }).subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(e -> e instanceof FeignException || e instanceof NoFallbackAvailableException, this::translate);
    }

    private RuntimeException translate(Throwable error) {
        while (error instanceof NoFallbackAvailableException && error.getCause() != null) error = error.getCause();
        int status = error instanceof FeignException feign ? feign.status() : -1;
        return switch (status) {
            case 401 -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
            case 403 -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            case 404 -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project or experiment not found");
            case 422 -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Project rule violated");
            default -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Project service is unavailable");
        };
    }
}
