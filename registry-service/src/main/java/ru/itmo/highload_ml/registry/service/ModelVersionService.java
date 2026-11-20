package ru.itmo.highload_ml.registry.service;

import java.time.Clock;
import ru.itmo.highload_ml.registry.application.PromotionEvents;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.registry.application.PromoteVersion;
import ru.itmo.highload_ml.registry.application.RegisterVersion;
import ru.itmo.highload_ml.registry.application.RegistryOperations.Version;
import ru.itmo.highload_ml.registry.application.RegistryOperations.VersionPage;
import ru.itmo.highload_ml.registry.application.RegistryOperations;
import ru.itmo.highload_ml.registry.exception.ModelVersionNotFoundException;
import ru.itmo.highload_ml.registry.model.ModelVersion;
import ru.itmo.highload_ml.registry.model.ModelVersionState;
import ru.itmo.highload_ml.registry.repository.JpaVersionWrites;
import ru.itmo.highload_ml.registry.repository.ModelVersionRepository;

@Service
@Transactional(readOnly = true)
public class ModelVersionService implements RegistryOperations.Versions {
    private final ModelVersionRepository versions;
    private final JpaVersionWrites writes;
    private final PromotionEvents events;
    private final RegisterVersion registration;
    private final PromoteVersion promotion = new PromoteVersion();

    public ModelVersionService(ModelVersionRepository versions, JpaVersionWrites writes, PromotionEvents events) {
        this.events = events;
        this.versions = versions;
        this.writes = writes;
        this.registration = new RegisterVersion(writes);
    }

    @Transactional
    public Version register(UUID projectId, UUID artifactId) {
        return registration.execute(projectId, artifactId);
    }

    public Version getById(UUID projectId, UUID id) {
        return JpaVersionWrites.snapshot(versions.findByIdAndProjectId(id, projectId)
                .orElseThrow(() -> new ModelVersionNotFoundException(id)));
    }

    public Page<Version> findAll(UUID projectId, Pageable pageable) {
        return versions.findByProjectId(projectId, pageable).map(JpaVersionWrites::snapshot);
    }

    public VersionPage findAll(UUID projectId, int page, int size) {
        var versions = findAll(projectId, PageRequest.of(page, size, Sort.by("version").descending()));
        return new VersionPage(versions.getContent(), versions.getTotalElements());
    }

    public Version getProduction(UUID projectId) {
        return JpaVersionWrites.snapshot(versions.findByProjectIdAndState(projectId, ModelVersionState.PRODUCTION)
                .orElseThrow(() -> new ModelVersionNotFoundException(projectId, "production")));
    }

    @Transactional
    public Version stage(UUID projectId, UUID id) {
        ModelVersion version = writes.locked(projectId, id);
        version.stage();
        versions.flush();
        return JpaVersionWrites.snapshot(version);
    }

    @Transactional
    public Version promote(UUID projectId, UUID id, UUID recipientId) {
        return JpaVersionWrites.snapshot(promotion.execute(writes, projectId, id, recipientId, events,
                Clock.systemUTC()));
    }
}
