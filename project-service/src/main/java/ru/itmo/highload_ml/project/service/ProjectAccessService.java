package ru.itmo.highload_ml.project.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.model.*;
import ru.itmo.highload_ml.project.repository.*;
import ru.itmo.highload_ml.shared.security.CurrentUser;

@Service("projectAccessService")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ProjectAccessService {
    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository memberships;
    private final CurrentUser currentUser;

    public enum Permission { READ, MANAGE, WRITE, REVIEW }

    public void requireExists(UUID projectId) {
        if (!projectRepository.existsById(projectId)) throw new ProjectNotFoundException(projectId);
    }
    public boolean allowed(UUID projectId, String permission) {
        require(projectId, Permission.valueOf(permission));
        return true;
    }
    public void require(UUID projectId, Permission permission) {
        requireExists(projectId);
        if (currentUser.supervisor()) return;
        var membership = memberships.findById(new ProjectMembershipId(projectId, currentUser.id()))
                .orElseThrow(() -> new AccessDeniedException("Project membership required"));
        var role = membership.getRole();
        boolean allowed = switch (permission) {
            case READ -> true;
            case MANAGE -> currentUser.hasRole("ML_ENGINEER") && role == ProjectRole.OWNER;
            case WRITE -> currentUser.hasRole("ML_ENGINEER") && role != ProjectRole.VIEWER;
            case REVIEW -> currentUser.hasRole("REVIEWER") && role != ProjectRole.VIEWER;
        };
        if (!allowed) throw new AccessDeniedException("Insufficient project permissions");
    }
    public boolean membershipAllowed(UUID projectId, UUID userId) {
        boolean ownMembership = currentUser.supervisor() || currentUser.id().equals(userId);
        require(projectId, ownMembership ? Permission.READ : Permission.MANAGE);
        return true;
    }
}
