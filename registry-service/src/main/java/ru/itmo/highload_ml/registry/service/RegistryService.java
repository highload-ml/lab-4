package ru.itmo.highload_ml.registry.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import ru.itmo.highload_ml.registry.api.dto.ModelVersionResponse;
import ru.itmo.highload_ml.registry.api.dto.RegisterModelVersionRequest;
import ru.itmo.highload_ml.registry.client.FeignRegistryDependencies;
import ru.itmo.highload_ml.registry.application.RegistryOperations;
import ru.itmo.highload_ml.security.Actor;

@Service
public class RegistryService {
    private final RegistryOperations operations;

    private final FeignRegistryDependencies dependencies;

    public RegistryService(FeignRegistryDependencies dependencies, RegistryOperations.Versions versions) {
        this.dependencies = dependencies;
        this.operations = new RegistryOperations(versions);
    }

    private static ModelVersionResponse response(RegistryOperations.Version version) {
        return new ModelVersionResponse(version.id(), version.projectId(), version.artifactId(), version.version(),
                version.state(), version.createdAt(), version.promotedAt());
    }

    public ModelVersionResponse register(UUID projectId, RegisterModelVersionRequest request, Actor actor) {
        return response(operations.register(projectId, request.artifactId(), dependencies.forActor(actor)));
    }

    public ModelVersionResponse getById(UUID projectId, UUID id, Actor actor) {
        return response(operations.getById(projectId, id, dependencies.forActor(actor)));
    }

    public Page<ModelVersionResponse> findAll(UUID projectId, Pageable pageable, Actor actor) {
        var result = operations.findAll(projectId, pageable.getPageNumber(), pageable.getPageSize(), dependencies.forActor(actor));
        return new PageImpl<>(result.items().stream().map(RegistryService::response).toList(), pageable, result.total());
    }

    public ModelVersionResponse getProduction(UUID projectId, Actor actor) {
        return response(operations.getProduction(projectId, dependencies.forActor(actor)));
    }

    public ModelVersionResponse stage(UUID projectId, UUID id, Actor actor) {
        return response(operations.stage(projectId, id, dependencies.forActor(actor)));
    }

    public ModelVersionResponse promote(UUID projectId, UUID id, Actor actor) {
        return response(operations.promote(projectId, id, dependencies.forActor(actor)));
    }
}
