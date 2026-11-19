package ru.itmo.highload_ml.tracking.repository;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import ru.itmo.highload_ml.tracking.model.Artifact;

@Repository
public interface ArtifactRepository extends ReactiveCrudRepository<Artifact, UUID> {
    Mono<Artifact> findByIdAndRunId(UUID id, UUID runId);
    Mono<Long> countByRunId(UUID runId);
    Flux<Artifact> findByRunId(UUID runId, Pageable pageable);
}
