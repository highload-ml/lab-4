package ru.itmo.highload_ml.registry.repository;

import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.registry.application.PromoteVersion;
import ru.itmo.highload_ml.registry.application.RegisterVersion;
import ru.itmo.highload_ml.registry.application.RegistryOperations.Version;
import ru.itmo.highload_ml.registry.exception.ModelVersionNotFoundException;
import ru.itmo.highload_ml.registry.model.ModelVersion;
import ru.itmo.highload_ml.registry.model.ModelVersionState;

@Component
@RequiredArgsConstructor
public class JpaVersionWrites implements RegisterVersion.Store, PromoteVersion.Store<ModelVersion> {
    private final ModelVersionRepository versions;
    private final RegistryCounterRepository counter;

    public boolean registered(UUID artifactId) { return versions.existsByArtifactId(artifactId); }

    public long nextVersion(UUID projectId) { return counter.allocate(projectId); }

    public Version insert(UUID projectId, UUID artifactId, long number) {
        return snapshot(versions.saveAndFlush(new ModelVersion(projectId, artifactId, number)));
    }

    public ModelVersion lockForPromotion(UUID projectId, UUID versionId) {
        counter.lock(projectId);
        return locked(projectId, versionId);
    }

    public ModelVersionState state(ModelVersion version) { return version.getState(); }

    public void archiveProduction(UUID projectId) {
        versions.findByProjectIdAndState(projectId, ModelVersionState.PRODUCTION).ifPresent(current -> {
            current.archive();
            versions.flush();
        });
    }

    public void promoteLocked(ModelVersion version, Instant at) {
        version.promote(at);
        versions.flush();
    }

    public ModelVersion locked(UUID projectId, UUID id) {
        return versions.findLockedByIdAndProjectId(id, projectId).orElseThrow(() -> new ModelVersionNotFoundException(id));
    }

    public static Version snapshot(ModelVersion version) {
        return new Version(version.getId(), version.getProjectId(), version.getArtifactId(),
                version.getVersion(), version.getState(), version.getCreatedAt(), version.getPromotedAt());
    }
}
