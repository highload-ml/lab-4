package ru.itmo.highload_ml.registry.application;

import java.util.UUID;
import ru.itmo.highload_ml.registry.application.RegistryOperations.Version;
import ru.itmo.highload_ml.registry.exception.ModelArtifactAlreadyRegisteredException;

public record RegisterVersion(Store store) {
    public interface Store {
        boolean registered(UUID artifactId);
        long nextVersion(UUID projectId);
        Version insert(UUID projectId, UUID artifactId, long number);
    }

    public Version execute(UUID projectId, UUID artifactId) {
        if (store.registered(artifactId)) throw new ModelArtifactAlreadyRegisteredException(artifactId);
        long number = store.nextVersion(projectId);
        return store.insert(projectId, artifactId, number);
    }
}
