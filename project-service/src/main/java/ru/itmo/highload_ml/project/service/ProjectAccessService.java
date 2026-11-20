package ru.itmo.highload_ml.project.service;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.application.ProjectAccess;
import ru.itmo.highload_ml.project.application.ProjectAccess.Permission;
import ru.itmo.highload_ml.shared.security.CurrentUser;

@Service("projectAccessService")
@Transactional(readOnly = true)
public class ProjectAccessService {
    private final ProjectAccess access;
    private final CurrentUser currentUser;

    public ProjectAccessService(ProjectAccess.Directory directory, CurrentUser currentUser) {
        this.access = new ProjectAccess(directory);
        this.currentUser = currentUser;
    }

    public void requireExists(UUID projectId) {
        access.requireExists(projectId);
    }
    public boolean allowed(UUID projectId, String permission) {
        require(projectId, Permission.valueOf(permission));
        return true;
    }
    public void require(UUID projectId, Permission permission) {
        try {
            access.require(projectId, permission, new ProjectAccess.Caller(currentUser.id(), currentUser.supervisor(),
                    currentUser.hasRole("ML_ENGINEER"), currentUser.hasRole("REVIEWER")));
        } catch (ProjectAccess.Denied denied) {
            throw new AccessDeniedException(denied.getMessage(), denied);
        }
    }

    public boolean membershipAllowed(UUID projectId, UUID userId) {
        boolean ownMembership = currentUser.supervisor() || currentUser.id().equals(userId);
        require(projectId, ownMembership ? Permission.READ : Permission.MANAGE);
        return true;
    }
}
