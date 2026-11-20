package ru.itmo.highload_ml.project.service;

import ru.itmo.highload_ml.project.application.MembershipChanges;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.api.dto.AddMemberRequest;
import ru.itmo.highload_ml.project.api.dto.MemberResponse;
import ru.itmo.highload_ml.project.api.dto.UpdateMemberRoleRequest;
import ru.itmo.highload_ml.project.exception.MembershipAlreadyExistsException;
import ru.itmo.highload_ml.project.exception.MembershipNotFoundException;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.mapper.ProjectMapper;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.ProjectMembershipId;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.repository.ProjectMembershipRepository;
import ru.itmo.highload_ml.project.repository.ProjectRepository;
import ru.itmo.highload_ml.project.repository.UserRepository;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ProjectMembershipService {

    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final ProjectMapper projectMapper;

    private final MembershipChanges<ProjectMembership> changes;

    public ProjectMembershipService(ProjectRepository projectRepository, ProjectMembershipRepository membershipRepository,
                                    UserRepository userRepository, ProjectMapper projectMapper,
                                    MembershipChanges.Store<ProjectMembership> store) {
        this.projectRepository = projectRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.projectMapper = projectMapper;
        this.changes = new MembershipChanges<>(store);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'MANAGE')")
    public MemberResponse addMember(UUID projectId, AddMemberRequest request) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        User user = userRepository.findById(request.userId())
                .orElseThrow(() -> new UserNotFoundException(request.userId()));
        if (membershipRepository.existsById(new ProjectMembershipId(projectId, user.getId()))) {
            throw new MembershipAlreadyExistsException(projectId, user.getId());
        }
        try {

            return projectMapper.toMemberResponse(
                    membershipRepository.saveAndFlush(new ProjectMembership(project, user, request.role())));
        } catch (DataIntegrityViolationException e) {
            throw new MembershipAlreadyExistsException(projectId, user.getId());
        }
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public MemberResponse getMember(UUID projectId, UUID userId) {
        return projectMapper.toMemberResponse(findMembership(projectId, userId));
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public Page<MemberResponse> findMembers(UUID projectId, Pageable pageable) {
        return membershipRepository.findByIdProjectId(projectId, pageable).map(projectMapper::toMemberResponse);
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

    private ProjectMembership findMembership(UUID projectId, UUID userId) {
        return membershipRepository.findWithUserById(new ProjectMembershipId(projectId, userId))
                .orElseThrow(() -> new MembershipNotFoundException(projectId, userId));
    }
}
