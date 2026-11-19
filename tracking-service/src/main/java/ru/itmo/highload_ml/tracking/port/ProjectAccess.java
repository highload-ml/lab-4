package ru.itmo.highload_ml.tracking.port;

import java.util.UUID;

import reactor.core.publisher.Mono;

import ru.itmo.highload_ml.security.Actor;

public interface ProjectAccess {
    Mono<Void> requireExperiment(UUID experimentId, String permission, boolean active, Actor actor);
}
