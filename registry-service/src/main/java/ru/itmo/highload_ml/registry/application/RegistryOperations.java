package ru.itmo.highload_ml.registry.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ru.itmo.highload_ml.registry.model.ModelVersionState;

/** Coordinates project authorization, artifact validation and local version operations. */
public class RegistryOperations {
    public record Version(UUID id, UUID projectId, UUID artifactId, long version, ModelVersionState state,
                          Instant createdAt, Instant promotedAt) {}

    public record VersionPage(List<Version> items, long total) {
        public VersionPage { items = List.copyOf(items); }
    }

    public interface Versions {
        Version register(UUID projectId, UUID artifactId);
        Version getById(UUID projectId, UUID id);
        VersionPage findAll(UUID projectId, int page, int size);
        Version getProduction(UUID projectId);
        Version stage(UUID projectId, UUID id);
        Version promote(UUID projectId, UUID id, UUID recipientId);
    }

    private final Versions versions;

    public RegistryOperations(Versions versions) {
        this.versions = versions;
    }

    public Version register(UUID projectId, UUID artifactId, AuthorizedAccess access) {
        access.require("ML_ENGINEER");
        RegistrationSource.requireEligible(projectId, artifactId, access);
        return versions.register(projectId, artifactId);
    }

    public Version getById(UUID projectId, UUID id, AuthorizedAccess access) {
        access.checkAccess(projectId, "READ");
        return versions.getById(projectId, id);
    }

    public VersionPage findAll(UUID projectId, int page, int size, AuthorizedAccess access) {
        access.checkAccess(projectId, "READ");
        return versions.findAll(projectId, page, size);
    }

    public Version getProduction(UUID projectId, AuthorizedAccess access) {
        access.checkAccess(projectId, "READ");
        return versions.getProduction(projectId);
    }

    public Version stage(UUID projectId, UUID id, AuthorizedAccess access) {
        access.require("REVIEWER");
        access.checkAccess(projectId, "REVIEW");
        return versions.stage(projectId, id);
    }

    public Version promote(UUID projectId, UUID id, AuthorizedAccess access) {
        access.require("REVIEWER");
        access.checkAccess(projectId, "REVIEW");
        return versions.promote(projectId, id, access.userId());
    }
}
