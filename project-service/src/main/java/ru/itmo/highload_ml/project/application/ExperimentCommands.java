package ru.itmo.highload_ml.project.application;

import java.util.UUID;
import ru.itmo.highload_ml.project.exception.ExperimentNameAlreadyTakenException;

public record ExperimentCommands<P, T, E extends ExperimentCommands.Draft<T>>(Store<P, T, E> store) {
    public interface Draft<T> {
        String getName();
        void setName(String name);
        void setDescription(String description);
        void addTag(T tag);
        void removeTag(T tag);
        void deactivate();
    }

    public interface Store<P, T, E> {
        P project(UUID id);
        boolean nameTaken(UUID projectId, String name);
        E insert(P project, String name, String description);
        E active(UUID projectId, UUID experimentId);
        T tag(UUID id);
        void saveChanges();
    }

    public E create(UUID projectId, String name, String description) {
        P project = store.project(projectId);
        requireNameFree(projectId, name);
        return store.insert(project, name, description);
    }

    public E update(UUID projectId, UUID experimentId, String name, String description) {
        E experiment = store.active(projectId, experimentId);
        if (!experiment.getName().equals(name)) {
            requireNameFree(projectId, name);
            experiment.setName(name);
        }
        experiment.setDescription(description);
        store.saveChanges();
        return experiment;
    }

    public E addTag(UUID projectId, UUID experimentId, UUID tagId) {
        E experiment = store.active(projectId, experimentId);
        experiment.addTag(store.tag(tagId));
        store.saveChanges();
        return experiment;
    }

    public E removeTag(UUID projectId, UUID experimentId, UUID tagId) {
        E experiment = store.active(projectId, experimentId);
        experiment.removeTag(store.tag(tagId));
        store.saveChanges();
        return experiment;
    }

    public void delete(UUID projectId, UUID experimentId) {
        E experiment = store.active(projectId, experimentId);
        experiment.deactivate();
        store.saveChanges();
    }

    private void requireNameFree(UUID projectId, String name) {
        if (store.nameTaken(projectId, name)) throw new ExperimentNameAlreadyTakenException(projectId, name);
    }
}
