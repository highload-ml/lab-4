package ru.itmo.highload_ml.tracking.service;

import java.util.UUID;
import java.util.function.LongConsumer;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import ru.itmo.highload_ml.security.Actor;
import ru.itmo.highload_ml.tracking.api.dto.*;
import ru.itmo.highload_ml.tracking.exception.*;
import ru.itmo.highload_ml.tracking.mapper.ArtifactMapper;
import ru.itmo.highload_ml.tracking.model.*;
import ru.itmo.highload_ml.tracking.port.FileMetadata;
import ru.itmo.highload_ml.tracking.repository.*;

@Service
@RequiredArgsConstructor
public class ArtifactService {
    private final RunRepository runs;
    private final ArtifactRepository artifacts;
    private final ArtifactMapper mapper;
    private final TransactionalOperator transactions;
    private final RunService runService;
    private final FileMetadata files;

    public Mono<ArtifactResponse> register(UUID id, CreateArtifactRequest request, Actor actor) {
        return runService.requireWrite(id, actor)
                .flatMap(projectId -> request.fileId() == null ? Mono.just(request.sizeBytes())
                        : files.size(projectId, request.fileId(), actor))
                .flatMap(size -> transactions.execute(status -> saveArtifact(id, request, size)).single());
    }

    private Mono<ArtifactResponse> saveArtifact(UUID id, CreateArtifactRequest request, long size) {
        return runs.lockById(id).switchIfEmpty(Mono.error(new RunNotFoundException(id))).flatMap(run -> {
            if (run.getStatus() != RunStatus.RUNNING)
                return Mono.error(new RunNotAcceptingArtifactsException(id, run.getStatus()));
            return artifacts.save(new Artifact(id, request.name(), request.type(), request.path(), size, request.fileId()))
                    .map(mapper::toResponse);
        });
    }
    public Mono<ArtifactResponse> getById(UUID runId, UUID artifactId, Actor actor) {
        return runService.requireRun(runId, actor).then(artifacts.findByIdAndRunId(artifactId, runId))
                .switchIfEmpty(Mono.error(new ArtifactNotFoundException(artifactId))).map(mapper::toResponse);
    }
    public Flux<ArtifactResponse> findAll(UUID runId, Pageable pageable, Actor actor, LongConsumer totalCount) {
        return runService.requireRun(runId, actor).then(artifacts.countByRunId(runId))
                .doOnNext(totalCount::accept).thenMany(artifacts.findByRunId(runId, pageable)).map(mapper::toResponse);
    }
    public Mono<ArtifactDetails> details(UUID id, Actor actor) {
        return artifacts.findById(id).switchIfEmpty(Mono.error(new ArtifactNotFoundException(id)))
                .flatMap(artifact -> runService.requireRun(artifact.getRunId(), actor).map(run ->
                        new ArtifactDetails(id, run.getExperimentId(), artifact.getType(), run.getStatus())));
    }
    public record ArtifactDetails(UUID id, UUID experimentId, ArtifactType type, RunStatus runStatus) { }
}
