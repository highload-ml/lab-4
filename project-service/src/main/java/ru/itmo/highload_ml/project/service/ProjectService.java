package ru.itmo.highload_ml.project.service;

import java.util.UUID;

import ru.itmo.highload_ml.project.application.ProjectCommands;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.itmo.highload_ml.project.api.dto.CreateProjectRequest;
import ru.itmo.highload_ml.project.api.dto.ProjectResponse;
import ru.itmo.highload_ml.project.api.dto.UpdateProjectRequest;
import ru.itmo.highload_ml.project.exception.ProjectNotFoundException;
import ru.itmo.highload_ml.project.mapper.ProjectMapper;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.User;
import ru.itmo.highload_ml.project.repository.ProjectRepository;
import ru.itmo.highload_ml.shared.security.CurrentUser;

@Service
@Transactional(readOnly = true)
public class ProjectService {

    private final CurrentUser currentUser;
    private final ProjectRepository projectRepository;
    private final ProjectMapper projectMapper;
    private final ProjectCommands<Project, User> commands;

    public ProjectService(CurrentUser currentUser, ProjectRepository projectRepository, ProjectMapper projectMapper,
                          ProjectCommands.Store<Project, User> store) {
        this.currentUser = currentUser;
        this.projectRepository = projectRepository;
        this.projectMapper = projectMapper;
        this.commands = new ProjectCommands<>(store);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('SUPERVISOR','ML_ENGINEER')")
    public ProjectResponse create(CreateProjectRequest request) {
        return projectMapper.toResponse(commands.create(currentUser.id(), request.name(), request.description()));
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
        return projectMapper.toResponse(commands.update(id, request.name(), request.description()));
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#id, 'MANAGE')")
    public void delete(UUID id) {
        commands.delete(id);
    }

    private Project findProject(UUID id) {
        return projectRepository.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }
}
