package ru.itmo.highload_ml.project.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.ExperimentCommands;
import ru.itmo.highload_ml.project.exception.ExperimentNotFoundException;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.exception.TagNotFoundException;
import ru.itmo.highload_ml.project.model.Experiment;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.Tag;

@Component
@RequiredArgsConstructor
public class JpaExperimentStore implements ExperimentCommands.Store<Project, Tag, Experiment> {
    private final ProjectRepository projects;
    private final ExperimentRepository experiments;
    private final TagRepository tags;

    public Project project(UUID id) {
        return projects.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    public boolean nameTaken(UUID projectId, String name) {
        return experiments.existsByProject_IdAndName(projectId, name);
    }

    public Experiment insert(Project project, String name, String description) {
        return experiments.saveAndFlush(new Experiment(project, name, description));
    }

    public Experiment active(UUID projectId, UUID experimentId) {
        return experiments.findByIdAndProject_IdAndActiveTrue(experimentId, projectId)
                .orElseThrow(() -> new ExperimentNotFoundException(experimentId));
    }

    public Tag tag(UUID id) {
        return tags.findById(id).orElseThrow(() -> new TagNotFoundException(id));
    }

    public void saveChanges() { experiments.flush(); }
}
