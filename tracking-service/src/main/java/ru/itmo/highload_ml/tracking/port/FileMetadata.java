package ru.itmo.highload_ml.tracking.port;

import java.util.UUID;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.security.Actor;

public interface FileMetadata {
    Mono<Long> size(UUID projectId, UUID fileId, Actor actor);
}
