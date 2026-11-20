package ru.itmo.highload_ml.project.application;

import java.util.Optional;
import java.util.UUID;
import ru.itmo.highload_ml.project.exception.TagNameAlreadyTakenException;
import ru.itmo.highload_ml.project.exception.TagNotFoundException;

public record TagCatalog(Store store) {
    public record Entry(UUID id, String name) {}

    public interface Store {
        boolean containsName(String name);
        Entry insert(String name);
        Optional<Entry> find(UUID id);
    }

    public Entry create(String name) {
        if (store.containsName(name)) throw new TagNameAlreadyTakenException(name);
        return store.insert(name);
    }

    public Entry get(UUID id) {
        return store.find(id).orElseThrow(() -> new TagNotFoundException(id));
    }
}
