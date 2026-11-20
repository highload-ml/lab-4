package ru.itmo.highload_ml.registry;

import java.util.UUID;
import static ru.itmo.highload_ml.registry.TestActor.ACTOR;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.itmo.highload_ml.registry.api.dto.RegisterModelVersionRequest;
import ru.itmo.highload_ml.registry.application.RegistryOperations.Version;
import ru.itmo.highload_ml.registry.model.ModelVersionState;
import ru.itmo.highload_ml.registry.client.FeignRegistryDependencies;
import ru.itmo.highload_ml.registry.client.ProjectClient;
import ru.itmo.highload_ml.registry.client.TrackingClient;
import ru.itmo.highload_ml.registry.exception.InvalidModelArtifactException;
import ru.itmo.highload_ml.registry.service.*;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class RegistryServiceTest {
    @Mock ProjectClient projects;
    @Mock TrackingClient tracking;
    @Mock ModelVersionService versions;
    RegistryService service;
    UUID project = UUID.randomUUID(), artifact = UUID.randomUUID(), user = UUID.randomUUID(), experiment = UUID.randomUUID();
    RegisterModelVersionRequest request = new RegisterModelVersionRequest(artifact);
    @BeforeEach void setup() {
        var dependencies = new FeignRegistryDependencies(projects, tracking);
        service = new RegistryService(dependencies, versions);
    }

    @Test void checksMembershipAndSourceBeforeDatabaseWrite() {
        when(tracking.artifact(artifact, ACTOR.getAuthorization())).thenReturn(new TrackingClient.ArtifactDetails(artifact, experiment, "MODEL", "COMPLETED"));
        when(projects.experiment(experiment, ACTOR.getAuthorization())).thenReturn(new ProjectClient.ExperimentDetails(experiment, project, false));
        when(versions.register(project, artifact)).thenReturn(new Version(
                UUID.randomUUID(), project, artifact, 1, ModelVersionState.NEW, null, null));
        service.register(project, request, ACTOR);
        var order = inOrder(projects, tracking, versions);
        order.verify(projects).checkAccess(project, "WRITE", ACTOR.getAuthorization());
        order.verify(tracking).artifact(artifact, ACTOR.getAuthorization());
        order.verify(projects).experiment(experiment, ACTOR.getAuthorization());
        order.verify(versions).register(project, artifact);
    }
    @Test void rejectsNonModel() {
        when(tracking.artifact(artifact, ACTOR.getAuthorization())).thenReturn(new TrackingClient.ArtifactDetails(artifact, experiment, "LOG", "COMPLETED"));
        assertThatThrownBy(() -> service.register(project, request, ACTOR)).isInstanceOf(InvalidModelArtifactException.class).hasMessageContaining("MODEL");
        verifyNoInteractions(versions);
    }
    @Test void rejectsUnfinishedRun() {
        when(tracking.artifact(artifact, ACTOR.getAuthorization())).thenReturn(new TrackingClient.ArtifactDetails(artifact, experiment, "MODEL", "RUNNING"));
        assertThatThrownBy(() -> service.register(project, request, ACTOR)).isInstanceOf(InvalidModelArtifactException.class).hasMessageContaining("COMPLETED");
        verifyNoInteractions(versions);
    }
    @Test void rejectsArtifactFromOtherProject() {
        when(tracking.artifact(artifact, ACTOR.getAuthorization())).thenReturn(new TrackingClient.ArtifactDetails(artifact, experiment, "MODEL", "COMPLETED"));
        when(projects.experiment(experiment, ACTOR.getAuthorization())).thenReturn(new ProjectClient.ExperimentDetails(experiment, UUID.randomUUID(), true));
        assertThatThrownBy(() -> service.register(project, request, ACTOR)).isInstanceOf(InvalidModelArtifactException.class).hasMessageContaining("another project");
        verifyNoInteractions(versions);
    }
    @Test void deniedMembershipDoesNotContactTrackingOrDatabase() {
        doThrow(new IllegalStateException("unavailable")).when(projects).checkAccess(project, "WRITE", ACTOR.getAuthorization());
        assertThatThrownBy(() -> service.register(project, request, ACTOR)).hasMessage("unavailable");
        verifyNoInteractions(tracking, versions);
    }
}
