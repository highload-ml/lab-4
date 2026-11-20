package ru.itmo.highload_ml.project.repository;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.MembershipChanges;
import ru.itmo.highload_ml.project.exception.MembershipNotFoundException;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.ProjectMembershipId;
import ru.itmo.highload_ml.project.model.ProjectRole;

@Component
@RequiredArgsConstructor
public class JpaMembershipChanges implements MembershipChanges.Store<ProjectMembership> {
    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;

    public ProjectMembership lockMember(UUID projectId, UUID userId) {
        projects.lockById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
        return memberships.findWithUserById(new ProjectMembershipId(projectId, userId))
                .orElseThrow(() -> new MembershipNotFoundException(projectId, userId));
    }

    public long ownerCount(UUID projectId) {
        return memberships.countByIdProjectIdAndRole(projectId, ProjectRole.OWNER);
    }

    public void remove(ProjectMembership member) {
        memberships.delete(member);
    }
}
