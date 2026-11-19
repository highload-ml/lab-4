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
import ru.itmo.highload_ml.tracking.port.FileMetadata;

@Component
@RequiredArgsConstructor
class FeignFileMetadata implements FileMetadata {
    private final FileClient client;

    @Override
    public Mono<Long> size(UUID projectId, UUID fileId, Actor actor) {
        return Mono.fromCallable(() -> {
                    var file = client.details(projectId, fileId, actor.getAuthorization());
                    if (file == null || !fileId.equals(file.fileId()) || !projectId.equals(file.projectId())) {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found in project");
                    }
                    return file.sizeBytes();
                }).subscribeOn(Schedulers.boundedElastic())
                .onErrorMap(e -> e instanceof FeignException || e instanceof NoFallbackAvailableException, this::translate);
    }

    private RuntimeException translate(Throwable error) {
        while (error instanceof NoFallbackAvailableException && error.getCause() != null) error = error.getCause();
        return switch (error) {
            case FeignException.Unauthorized ignored -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
            case FeignException.Forbidden ignored -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
            case FeignException.NotFound ignored -> new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found in project");
            default -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "File service is unavailable");
        };
    }
}
