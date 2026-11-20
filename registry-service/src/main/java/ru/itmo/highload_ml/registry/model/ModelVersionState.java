package ru.itmo.highload_ml.registry.model;

import java.util.UUID;
import ru.itmo.highload_ml.registry.exception.InvalidModelVersionTransitionException;

public enum ModelVersionState {
    NEW, STAGING, PRODUCTION, ARCHIVED;

    public ModelVersionState transitionTo(UUID versionId, ModelVersionState target) {
        boolean allowed = switch (this) {
            case NEW -> target == STAGING;
            case STAGING -> target == PRODUCTION;
            case PRODUCTION -> target == ARCHIVED;
            case ARCHIVED -> false;
        };
        if (!allowed) throw new InvalidModelVersionTransitionException(versionId, this, target);
        return target;
    }
}
