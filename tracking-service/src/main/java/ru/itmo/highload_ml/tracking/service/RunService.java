package ru.itmo.highload_ml.tracking.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import ru.itmo.highload_ml.security.Actor;
import ru.itmo.highload_ml.tracking.api.dto.*;
import ru.itmo.highload_ml.tracking.exception.*;
import ru.itmo.highload_ml.tracking.mapper.RunMapper;
import ru.itmo.highload_ml.tracking.model.*;
import ru.itmo.highload_ml.tracking.port.ProjectAccess;
import ru.itmo.highload_ml.tracking.repository.RunRepository;
import ru.itmo.highload_ml.tracking.repository.RunOutbox;

@Service
@RequiredArgsConstructor
public class RunService {
    private final RunRepository runs;
    private final RunMapper mapper;
    private final ProjectAccess projects;
    private final TransactionalOperator transactions;
    private final RunOutbox outbox;

    public Mono<RunResponse> create(UUID experimentId, CreateRunRequest request, Actor actor) {
        actor.require("ML_ENGINEER");
        return projects.requireExperiment(experimentId, "WRITE", true, actor)
                .then(Mono.defer(() -> runs.save(new Run(experimentId, actor.getId(), request.name()))))
                .map(mapper::toResponse);
    }
    public Mono<RunResponse> getById(UUID id, Actor actor) { return requireRun(id, actor).map(mapper::toResponse); }
    public Mono<Run> requireRun(UUID id, Actor actor) {
        return findRun(id).flatMap(run -> projects.requireExperiment(run.getExperimentId(), "READ", false, actor).thenReturn(run));
    }
    public Mono<UUID> requireWrite(UUID id, Actor actor) {
        actor.require("ML_ENGINEER");
        return findRun(id).flatMap(run -> {
            if (!actor.supervisor() && !actor.getId().equals(run.getAuthorId()))
                return Mono.error(new AccessDeniedException("Only the run author may modify it"));
            return projects.requireExperiment(run.getExperimentId(), "WRITE", false, actor);
        });
    }
    private Mono<Run> findRun(UUID id) {
        return runs.findById(id).switchIfEmpty(Mono.error(new RunNotFoundException(id)));
    }
    public Flux<RunResponse> findAll(UUID experimentId, Pageable page, Actor actor) {
        return projects.requireExperiment(experimentId, "READ", false, actor).thenMany(Flux.defer(() ->
                runs.findByExperimentId(experimentId, page)
                        .concatWith(Flux.defer(() -> runs.findByExperimentId(experimentId, page.next()).take(1)))))
                .map(mapper::toResponse);
    }

    public Mono<RunResponse> start(UUID id, Actor actor) { return transition(id, RunStatus.RUNNING, actor); }
    public Mono<RunResponse> complete(UUID id, Actor actor) { return transition(id, RunStatus.COMPLETED, actor); }
    public Mono<RunResponse> fail(UUID id, Actor actor) { return transition(id, RunStatus.FAILED, actor); }

    private Mono<RunResponse> transition(UUID id, RunStatus target, Actor actor) {
        return requireWrite(id, actor).flatMap(projectId ->
                transactions.execute(status -> updateState(id, projectId, target)).single());
    }

    private Mono<RunResponse> updateState(UUID id, UUID projectId, RunStatus target) {
        return runs.lockById(id).switchIfEmpty(Mono.error(new RunNotFoundException(id))).flatMap(run -> {
            Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
            run.transitionTo(target, now);
            return runs.save(run).flatMap(saved -> {
                if (target == RunStatus.RUNNING) return Mono.just(mapper.toResponse(saved));
                return outbox.append(projectId, saved, now).thenReturn(mapper.toResponse(saved));
            });
        });
    }
}
