package ru.itmo.highload_ml.project.model;

import java.util.UUID;
import java.util.function.LongSupplier;
import ru.itmo.highload_ml.project.exception.LastOwnerRemovalException;

public enum ProjectRole {
    OWNER, EDITOR, VIEWER;

    public void requireRemovable(UUID projectId, LongSupplier ownerCount) {
        if (this == OWNER && ownerCount.getAsLong() <= 1) throw new LastOwnerRemovalException(projectId);
    }
}
