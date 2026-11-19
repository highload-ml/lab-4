package ru.itmo.highload_ml.project.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.ProjectCommands;
import ru.itmo.highload_ml.project.exception.*;
import ru.itmo.highload_ml.project.model.*;

@Component
@RequiredArgsConstructor
public class JpaProjectStore implements ProjectCommands.Store<Project, User> {
    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;
    private final UserRepository users;
    private final ExperimentRepository experiments;

    public User owner(UUID id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    public boolean nameTaken(String name) { return projects.existsByName(name); }

    public Project insert(String name, String description) {
        try {
            return projects.saveAndFlush(new Project(name, description));
        } catch (DataIntegrityViolationException e) {
            throw new ProjectNameAlreadyTakenException(name);
        }
    }

    public void assignOwner(Project project, User owner) {
        memberships.saveAndFlush(new ProjectMembership(project, owner, ProjectRole.OWNER));
    }

    public Project load(UUID id) {
        return projects.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    public String name(Project project) { return project.getName(); }

    public void update(Project project, String name, String description) {
        project.setName(name);
        project.setDescription(description);
        try {
            projects.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ProjectNameAlreadyTakenException(name);
        }
    }

    public boolean hasExperiments(UUID id) { return experiments.existsByProject_Id(id); }

    public void removeWithMemberships(UUID id) {
        memberships.deleteAllByIdProjectId(id);
        projects.deleteById(id);
    }
}
