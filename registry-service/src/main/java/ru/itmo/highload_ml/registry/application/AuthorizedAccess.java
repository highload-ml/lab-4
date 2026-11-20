package ru.itmo.highload_ml.registry.application;

import java.util.UUID;

/** Checks rights and reads source metadata on behalf of the caller. */
public interface AuthorizedAccess {
    record Artifact(UUID experimentId, String type, String runStatus) {}

    UUID userId();
    void require(String role);
    void checkAccess(UUID projectId, String permission);
    UUID experimentProject(UUID experimentId);
    Artifact load(UUID artifactId);
}
