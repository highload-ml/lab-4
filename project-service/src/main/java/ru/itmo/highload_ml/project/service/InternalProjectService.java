package ru.itmo.highload_ml.project.service;

import ru.itmo.highload_ml.project.application.ProjectAccess.Permission;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.itmo.highload_ml.project.api.internal.InternalProjectController.ExperimentDetails;
import ru.itmo.highload_ml.project.api.internal.InternalProjectController.MembershipDetails;
import ru.itmo.highload_ml.project.api.internal.InternalProjectController.ProjectDetails;
import ru.itmo.highload_ml.project.exception.ExperimentNotFoundException;
import ru.itmo.highload_ml.project.exception.NotProjectMemberException;
import ru.itmo.highload_ml.project.model.ProjectMembershipId;
import ru.itmo.highload_ml.project.repository.ExperimentRepository;
import ru.itmo.highload_ml.project.repository.ProjectMembershipRepository;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class InternalProjectService {
    private final ProjectAccessService projectAccess;
    private final ExperimentRepository experiments;
    private final ProjectMembershipRepository memberships;

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public ProjectDetails project(UUID projectId) {
        return new ProjectDetails(projectId);
    }

    @PreAuthorize("isAuthenticated()")
    public ExperimentDetails experiment(UUID experimentId) {
        var experiment = experiments.findById(experimentId)
                .orElseThrow(() -> new ExperimentNotFoundException(experimentId));
        projectAccess.require(experiment.getProjectId(), Permission.READ);
        return new ExperimentDetails(experiment.getId(), experiment.getProjectId(), experiment.isActive());
    }

    @PreAuthorize("@projectAccessService.membershipAllowed(#projectId, #userId)")
    public MembershipDetails membership(UUID projectId, UUID userId) {
        var membership = memberships.findById(new ProjectMembershipId(projectId, userId))
                .orElseThrow(() -> new NotProjectMemberException(projectId, userId));
        return new MembershipDetails(projectId, userId, membership.getRole());
    }

    @PreAuthorize("isAuthenticated()")
    public void checkAccess(UUID projectId, Permission permission) {
        projectAccess.require(projectId, permission);
    }
}
