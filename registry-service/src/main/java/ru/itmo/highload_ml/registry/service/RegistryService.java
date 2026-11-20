package ru.itmo.highload_ml.registry.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import ru.itmo.highload_ml.registry.api.dto.ModelVersionResponse;
import ru.itmo.highload_ml.registry.api.dto.RegisterModelVersionRequest;
import ru.itmo.highload_ml.registry.client.ProjectClient;
import ru.itmo.highload_ml.registry.client.TrackingClient;
import ru.itmo.highload_ml.registry.exception.InvalidModelArtifactException;
import ru.itmo.highload_ml.security.Actor;

@Service
@RequiredArgsConstructor
public class RegistryService {
    private final ProjectClient projects;
    private final TrackingClient tracking;
    private final ModelVersionService versions;

    public ModelVersionResponse register(UUID projectId, RegisterModelVersionRequest request, Actor actor) {
        actor.require("ML_ENGINEER");
        projects.checkAccess(projectId, "WRITE", actor.getAuthorization());
        var artifact = tracking.artifact(request.artifactId(), actor.getAuthorization());
        if (!"MODEL".equals(artifact.type())) {
            throw new InvalidModelArtifactException(request.artifactId(), "artifact type must be MODEL");
        }
        if (!"COMPLETED".equals(artifact.runStatus())) {
            throw new InvalidModelArtifactException(request.artifactId(), "source run must be COMPLETED");
        }

        if (!projectId.equals(projects.experiment(artifact.experimentId(), actor.getAuthorization()).projectId())) {
            throw new InvalidModelArtifactException(request.artifactId(), "artifact belongs to another project");
        }
        return versions.register(projectId, request.artifactId());
    }

    public ModelVersionResponse getById(UUID projectId, UUID id, Actor actor) {
        projects.checkAccess(projectId, "READ", actor.getAuthorization());
        return versions.getById(projectId, id);
    }

    public Page<ModelVersionResponse> findAll(UUID projectId, Pageable pageable, Actor actor) {
        projects.checkAccess(projectId, "READ", actor.getAuthorization());
        return versions.findAll(projectId, pageable);
    }

    public ModelVersionResponse getProduction(UUID projectId, Actor actor) {
        projects.checkAccess(projectId, "READ", actor.getAuthorization());
        return versions.getProduction(projectId);
    }

    public ModelVersionResponse stage(UUID projectId, UUID id, Actor actor) {
        actor.require("REVIEWER");
        projects.checkAccess(projectId, "REVIEW", actor.getAuthorization());
        return versions.stage(projectId, id);
    }

    public ModelVersionResponse promote(UUID projectId, UUID id, Actor actor) {
        actor.require("REVIEWER");
        projects.checkAccess(projectId, "REVIEW", actor.getAuthorization());
        return versions.promote(projectId, id, actor.getId());
    }
}
