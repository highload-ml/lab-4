package ru.itmo.highload_ml.project.application;

import java.util.UUID;
import ru.itmo.highload_ml.project.exception.ProjectHasExperimentsException;
import ru.itmo.highload_ml.project.exception.ProjectNameAlreadyTakenException;

public record ProjectCommands<P, U>(Store<P, U> store) {
    public interface Store<P, U> {
        U owner(UUID id);
        boolean nameTaken(String name);
        P insert(String name, String description);
        void assignOwner(P project, U user);
        P load(UUID id);
        String name(P project);
        void update(P project, String name, String description);
        boolean hasExperiments(UUID projectId);
        void removeWithMemberships(UUID projectId);
    }

    public P create(UUID ownerId, String name, String description) {
        U owner = store.owner(ownerId);
        requireAvailable(name);
        P project = store.insert(name, description);
        store.assignOwner(project, owner);
        return project;
    }

    public P update(UUID id, String name, String description) {
        P project = store.load(id);
        if (!store.name(project).equals(name)) requireAvailable(name);
        store.update(project, name, description);
        return project;
    }

    public void delete(UUID id) {
        store.load(id);
        if (store.hasExperiments(id)) throw new ProjectHasExperimentsException(id);
        store.removeWithMemberships(id);
    }

    private void requireAvailable(String name) {
        if (store.nameTaken(name)) throw new ProjectNameAlreadyTakenException(name);
    }
}
