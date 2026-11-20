package ru.itmo.highload_ml.project.application;

import java.util.UUID;
import ru.itmo.highload_ml.project.exception.MembershipAlreadyExistsException;
import ru.itmo.highload_ml.project.model.ProjectRole;

/** Membership reads and creation independent of the persistence API. */
public record MembershipDirectory<P, U, M, Q, R>(Store<P, U, M, Q, R> store) {
    public interface Store<P, U, M, Q, R> {
        P project(UUID projectId);
        U user(UUID userId);
        UUID userId(U user);
        boolean contains(UUID projectId, UUID userId);
        M insert(P project, U user, ProjectRole role);
        M get(UUID projectId, UUID userId);
        R find(UUID projectId, Q page);
    }

    public M add(UUID projectId, UUID userId, ProjectRole role) {
        P project = store.project(projectId);
        U user = store.user(userId);
        UUID memberId = store.userId(user);
        if (store.contains(projectId, memberId)) {
            throw new MembershipAlreadyExistsException(projectId, memberId);
        }
        return store.insert(project, user, role);
    }

    public M get(UUID projectId, UUID userId) {
        return store.get(projectId, userId);
    }

    public R find(UUID projectId, Q page) {
        return store.find(projectId, page);
    }
}
