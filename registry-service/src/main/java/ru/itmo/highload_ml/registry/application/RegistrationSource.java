package ru.itmo.highload_ml.registry.application;

import java.util.UUID;
import ru.itmo.highload_ml.registry.exception.InvalidModelArtifactException;

public final class RegistrationSource {
    private RegistrationSource() {}

    public static void requireEligible(UUID projectId, UUID artifactId, AuthorizedAccess caller) {
        caller.checkAccess(projectId, "WRITE");
        var artifact = caller.load(artifactId);
        if (!"MODEL".equals(artifact.type())) {
            throw new InvalidModelArtifactException(artifactId, "artifact type must be MODEL");
        }
        if (!"COMPLETED".equals(artifact.runStatus())) {
            throw new InvalidModelArtifactException(artifactId, "source run must be COMPLETED");
        }
        if (!projectId.equals(caller.experimentProject(artifact.experimentId()))) {
            throw new InvalidModelArtifactException(artifactId, "artifact belongs to another project");
        }
    }
}
