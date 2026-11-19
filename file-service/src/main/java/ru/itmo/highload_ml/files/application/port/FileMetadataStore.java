package ru.itmo.highload_ml.files.application.port;

import java.time.Instant;
import java.util.UUID;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.FileMetadata;

public interface FileMetadataStore {
    Mono<FileMetadata> createPending(UUID projectId, String name, String type);
    Mono<FileMetadata> complete(UUID id, long size);
    Mono<FileMetadata> findReady(UUID projectId, UUID id);
    Flux<FileMetadata> claimStale(Instant before);
    Mono<Void> deletePending(UUID id);
}
