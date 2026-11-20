package ru.itmo.highload_ml.project.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.MembershipDirectory;
import ru.itmo.highload_ml.project.exception.MembershipAlreadyExistsException;
import ru.itmo.highload_ml.project.exception.MembershipNotFoundException;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.ProjectMembershipId;
import ru.itmo.highload_ml.project.model.ProjectRole;
import ru.itmo.highload_ml.project.model.User;

@Component
@RequiredArgsConstructor
public class JpaMembershipDirectory implements MembershipDirectory.Store<Project, User, ProjectMembership, Pageable, Page<ProjectMembership>> {
    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;
    private final UserRepository users;

    public Project project(UUID id) {
        return projects.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    public User user(UUID id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    public UUID userId(User user) { return user.getId(); }

    public boolean contains(UUID projectId, UUID userId) {
        return memberships.existsById(new ProjectMembershipId(projectId, userId));
    }

    public ProjectMembership insert(Project project, User user, ProjectRole role) {
        try {
            return memberships.saveAndFlush(new ProjectMembership(project, user, role));
        } catch (DataIntegrityViolationException conflict) {
            throw new MembershipAlreadyExistsException(project.getId(), user.getId());
        }
    }

    public ProjectMembership get(UUID projectId, UUID userId) {
        return memberships.findWithUserById(new ProjectMembershipId(projectId, userId))
                .orElseThrow(() -> new MembershipNotFoundException(projectId, userId));
    }

    public Page<ProjectMembership> find(UUID projectId, Pageable page) {
        return memberships.findByIdProjectId(projectId, page);
    }
}
