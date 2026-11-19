package ru.itmo.highload_ml.files.application.port;

import java.util.UUID;
import reactor.core.publisher.Mono;

public interface ProjectAccess {
    Mono<Void> require(UUID projectId, String permission, String authorization);
}
