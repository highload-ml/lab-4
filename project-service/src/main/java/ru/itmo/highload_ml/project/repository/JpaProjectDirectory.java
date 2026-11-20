package ru.itmo.highload_ml.project.repository;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.ProjectAccess;
import ru.itmo.highload_ml.project.model.*;

@Component
@RequiredArgsConstructor
public class JpaProjectDirectory implements ProjectAccess.Directory {
    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;

    public boolean exists(UUID projectId) { return projects.existsById(projectId); }

    public Optional<ProjectRole> role(UUID projectId, UUID userId) {
        return memberships.findById(new ProjectMembershipId(projectId, userId)).map(ProjectMembership::getRole);
    }
}
