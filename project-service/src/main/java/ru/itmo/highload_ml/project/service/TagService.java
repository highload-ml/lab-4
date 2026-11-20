package ru.itmo.highload_ml.project.service;

import ru.itmo.highload_ml.project.application.TagCatalog;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.highload_ml.project.api.dto.CreateTagRequest;
import ru.itmo.highload_ml.project.api.dto.TagResponse;
import ru.itmo.highload_ml.project.model.Tag;
import ru.itmo.highload_ml.project.repository.TagRepository;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class TagService {

    private final TagRepository tagRepository;

    private final TagCatalog catalog;

    public TagService(TagRepository tagRepository, TagCatalog.Store store) {
        this.tagRepository = tagRepository;
        this.catalog = new TagCatalog(store);
    }

    @Transactional
    @PreAuthorize("hasAnyRole('SUPERVISOR','ML_ENGINEER')")
    public TagResponse create(CreateTagRequest request) {
        var created = catalog.create(request.name());
        return new TagResponse(created.id(), created.name());
    }

    @PreAuthorize("isAuthenticated()")
    public TagResponse getById(UUID tagId) {
        var tag = catalog.get(tagId);
        return new TagResponse(tag.id(), tag.name());
    }

    @PreAuthorize("isAuthenticated()")
    public Page<TagResponse> findAll(Pageable pageable) {
        return tagRepository.findAll(pageable).map(TagService::toResponse);
    }

    private static TagResponse toResponse(Tag tag) {
        return new TagResponse(tag.getId(), tag.getName());
    }
}
