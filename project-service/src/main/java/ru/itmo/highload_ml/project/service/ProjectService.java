package ru.itmo.highload_ml.project.service;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.itmo.highload_ml.project.api.dto.CreateProjectRequest;
import ru.itmo.highload_ml.project.api.dto.ProjectResponse;
import ru.itmo.highload_ml.project.api.dto.UpdateProjectRequest;
import ru.itmo.highload_ml.project.exception.ProjectHasExperimentsException;
import ru.itmo.highload_ml.project.exception.ProjectNameAlreadyTakenException;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.exception.UserNotFoundException;
import ru.itmo.highload_ml.project.mapper.ProjectMapper;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.ProjectMembership;
import ru.itmo.highload_ml.project.model.ProjectRole;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.repository.ExperimentRepository;
import ru.itmo.highload_ml.project.repository.ProjectMembershipRepository;
import ru.itmo.highload_ml.project.repository.ProjectRepository;
import ru.itmo.highload_ml.project.repository.UserRepository;
import ru.itmo.highload_ml.shared.security.CurrentUser;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ProjectService {

    private final CurrentUser currentUser;
    private final ProjectRepository projectRepository;
    private final ProjectMembershipRepository membershipRepository;
    private final ProjectMapper projectMapper;
    private final UserRepository userRepository;
    private final ExperimentRepository experimentRepository;

    @Transactional
    @PreAuthorize("hasAnyRole('SUPERVISOR','ML_ENGINEER')")
    public ProjectResponse create(CreateProjectRequest request) {
        User owner = userRepository.findById(currentUser.id())
                .orElseThrow(() -> new UserNotFoundException(currentUser.id()));

        requireNameFree(request.name());
        Project project;
        try {
            project = projectRepository.saveAndFlush(new Project(request.name(), request.description()));
        } catch (DataIntegrityViolationException e) {
            throw new ProjectNameAlreadyTakenException(request.name());
        }
        membershipRepository.saveAndFlush(new ProjectMembership(project, owner, ProjectRole.OWNER));
        return projectMapper.toResponse(project);
    }

    @PreAuthorize("@projectAccessService.allowed(#id, 'READ')")
    public ProjectResponse getById(UUID id) {
        return projectMapper.toResponse(findProject(id));
    }

    @PreAuthorize("isAuthenticated()")
    public Page<ProjectResponse> findAll(Pageable pageable) {
        return (currentUser.supervisor() ? projectRepository.findAll(pageable)
                : projectRepository.findVisible(currentUser.id(), pageable)).map(projectMapper::toResponse);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#id, 'MANAGE')")
    public ProjectResponse update(UUID id, UpdateProjectRequest request) {
        Project project = findProject(id);
        if (!project.getName().equals(request.name())) {
            requireNameFree(request.name());
            project.setName(request.name());
        }
        project.setDescription(request.description());
        try {
            projectRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ProjectNameAlreadyTakenException(request.name());
        }
        return projectMapper.toResponse(project);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#id, 'MANAGE')")
    public void delete(UUID id) {
        findProject(id);
        if (experimentRepository.existsByProject_Id(id)) {
            throw new ProjectHasExperimentsException(id);
        }
        membershipRepository.deleteAllByIdProjectId(id);
        projectRepository.deleteById(id);
    }

    private Project findProject(UUID id) {
        return projectRepository.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    private void requireNameFree(String name) {
        if (projectRepository.existsByName(name)) {
            throw new ProjectNameAlreadyTakenException(name);
        }
    }
}
