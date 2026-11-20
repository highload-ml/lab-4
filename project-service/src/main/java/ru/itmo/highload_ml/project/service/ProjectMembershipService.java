package ru.itmo.highload_ml.project.service;

import ru.itmo.highload_ml.project.application.MembershipChanges;
import ru.itmo.highload_ml.project.application.MembershipDirectory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.api.dto.AddMemberRequest;
import ru.itmo.highload_ml.project.api.dto.MemberResponse;
import ru.itmo.highload_ml.project.api.dto.UpdateMemberRoleRequest;
import ru.itmo.highload_ml.project.mapper.ProjectMapper;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.User;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProjectMembershipService {

    private final ProjectMapper projectMapper;
    private final MembershipChanges<ProjectMembership> changes;
    private final MembershipDirectory<Project, User, ProjectMembership, Pageable, Page<ProjectMembership>> directory;

    public ProjectMembershipService(ProjectMapper projectMapper,
            MembershipChanges.Store<ProjectMembership> changes,
            MembershipDirectory.Store<Project, User, ProjectMembership, Pageable, Page<ProjectMembership>> directory) {
        this.projectMapper = projectMapper;
        this.changes = new MembershipChanges<>(changes);
        this.directory = new MembershipDirectory<>(directory);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'MANAGE')")
    public MemberResponse addMember(UUID projectId, AddMemberRequest request) {
        return projectMapper.toMemberResponse(directory.add(projectId, request.userId(), request.role()));
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public MemberResponse getMember(UUID projectId, UUID userId) {
        return projectMapper.toMemberResponse(directory.get(projectId, userId));
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public Page<MemberResponse> findMembers(UUID projectId, Pageable pageable) {
        return directory.find(projectId, pageable).map(projectMapper::toMemberResponse);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'MANAGE')")
    public MemberResponse changeRole(UUID projectId, UUID userId, UpdateMemberRoleRequest request) {
        return projectMapper.toMemberResponse(changes.changeRole(projectId, userId, request.role()));
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'MANAGE')")
    public void removeMember(UUID projectId, UUID userId) {
        changes.remove(projectId, userId);
    }

}
