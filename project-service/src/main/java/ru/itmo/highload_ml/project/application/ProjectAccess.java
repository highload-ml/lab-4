package ru.itmo.highload_ml.project.application;

import java.util.Optional;
import java.util.UUID;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.model.ProjectRole;

public record ProjectAccess(Directory directory) {
    public enum Permission { READ, MANAGE, WRITE, REVIEW }

    public interface Directory {
        boolean exists(UUID projectId);
        Optional<ProjectRole> role(UUID projectId, UUID userId);
    }

    public record Caller(UUID id, boolean supervisor, boolean engineer, boolean reviewer) {}

    public static class Denied extends RuntimeException {
        public Denied(String message) { super(message); }
    }

    public void requireExists(UUID projectId) {
        if (!directory.exists(projectId)) throw new ProjectNotFoundException(projectId);
    }

    public void require(UUID projectId, Permission permission, Caller caller) {
        requireExists(projectId);
        if (caller.supervisor()) return;
        var role = directory.role(projectId, caller.id())
                .orElseThrow(() -> new Denied("Project membership required"));
        boolean allowed = switch (permission) {
            case READ -> true;
            case MANAGE -> caller.engineer() && role == ProjectRole.OWNER;
            case WRITE -> caller.engineer() && role != ProjectRole.VIEWER;
            case REVIEW -> caller.reviewer() && role != ProjectRole.VIEWER;
        };
        if (!allowed) throw new Denied("Insufficient project permissions");
    }
}
