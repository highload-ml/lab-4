package ru.itmo.highload_ml.project.repository;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ru.itmo.highload_ml.project.application.TagCatalog;
import ru.itmo.highload_ml.project.model.Tag;

@Component
@RequiredArgsConstructor
public class JpaTagCatalog implements TagCatalog.Store {
    private final TagRepository tags;

    public boolean containsName(String name) { return tags.existsByName(name); }

    public TagCatalog.Entry insert(String name) {
        return entry(tags.saveAndFlush(new Tag(name)));
    }

    public Optional<TagCatalog.Entry> find(UUID id) {
        return tags.findById(id).map(JpaTagCatalog::entry);
    }

    private static TagCatalog.Entry entry(Tag tag) {
        return new TagCatalog.Entry(tag.getId(), tag.getName());
    }
}
