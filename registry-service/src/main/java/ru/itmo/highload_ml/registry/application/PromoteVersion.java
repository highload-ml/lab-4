package ru.itmo.highload_ml.registry.application;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ru.itmo.highload_ml.registry.model.ModelVersionState;

public class PromoteVersion {
    public interface Store<V> {
        V lockForPromotion(UUID projectId, UUID versionId);
        ModelVersionState state(V version);
        void archiveProduction(UUID projectId);
        void promoteLocked(V version, Instant at);
    }

    public <V> V execute(Store<V> store, UUID projectId, UUID versionId, Clock clock) {
        V target = store.lockForPromotion(projectId, versionId);
        store.state(target).transitionTo(versionId, ModelVersionState.PRODUCTION);
        store.archiveProduction(projectId);
        store.promoteLocked(target, clock.instant().truncatedTo(ChronoUnit.MICROS));
        return target;
    }
}
