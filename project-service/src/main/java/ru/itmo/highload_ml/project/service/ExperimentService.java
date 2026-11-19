package ru.itmo.highload_ml.project.service;

import java.util.UUID;

import ru.itmo.highload_ml.project.application.ExperimentCommands;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.itmo.highload_ml.project.api.dto.CreateExperimentRequest;
import ru.itmo.highload_ml.project.api.dto.ExperimentResponse;
import ru.itmo.highload_ml.project.exception.ExperimentNotFoundException;
import ru.itmo.highload_ml.project.mapper.ExperimentMapper;
import ru.itmo.highload_ml.project.model.Experiment;
import ru.itmo.highload_ml.project.model.Project;
import ru.itmo.highload_ml.project.model.Tag;
import ru.itmo.highload_ml.project.repository.ExperimentRepository;

@Service
@Transactional(readOnly = true)
public class ExperimentService {

    private final ExperimentRepository experimentRepository;
    private final ExperimentMapper mapper;
    private final ExperimentCommands<Project, Tag, Experiment> commands;

    public ExperimentService(ExperimentRepository experimentRepository, ExperimentMapper mapper,
                             ExperimentCommands.Store<Project, Tag, Experiment> store) {
        this.experimentRepository = experimentRepository;
        this.mapper = mapper;
        this.commands = new ExperimentCommands<>(store);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'WRITE')")
    public ExperimentResponse create(UUID projectId, CreateExperimentRequest request) {
        return mapper.toResponse(commands.create(projectId, request.name(), request.description()));
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public ExperimentResponse getById(UUID projectId, UUID experimentId) {
        return mapper.toResponse(experimentRepository.findWithTagsByIdAndProject_IdAndActiveTrue(experimentId, projectId)
                .orElseThrow(() -> new ExperimentNotFoundException(experimentId)));
    }

    @PreAuthorize("@projectAccessService.allowed(#projectId, 'READ')")
    public Page<ExperimentResponse> findAll(UUID projectId, UUID tagId, Pageable pageable) {
        Page<Experiment> page = tagId == null
                ? experimentRepository.findByProject_IdAndActiveTrue(projectId, pageable)
                : experimentRepository.findByProject_IdAndActiveTrueAndTags_Id(projectId, tagId, pageable);

        return page.map(mapper::toResponse);
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'WRITE')")
    public ExperimentResponse update(UUID projectId, UUID experimentId, CreateExperimentRequest request) {
        return mapper.toResponse(commands.update(projectId, experimentId, request.name(), request.description()));
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'WRITE')")
    public ExperimentResponse addTag(UUID projectId, UUID experimentId, UUID tagId) {
        return mapper.toResponse(commands.addTag(projectId, experimentId, tagId));
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'WRITE')")
    public ExperimentResponse removeTag(UUID projectId, UUID experimentId, UUID tagId) {
        return mapper.toResponse(commands.removeTag(projectId, experimentId, tagId));
    }

    @Transactional
    @PreAuthorize("@projectAccessService.allowed(#projectId, 'WRITE')")
    public void delete(UUID projectId, UUID experimentId) {
        commands.delete(projectId, experimentId);
    }
}
