package ru.itmo.highload_ml.registry.client;

import java.util.UUID;
import ru.itmo.highload_ml.registry.application.AuthorizedAccess;
import ru.itmo.highload_ml.security.Actor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FeignRegistryDependencies {
    private final ProjectClient projects;
    private final TrackingClient tracking;

    public AuthorizedAccess forActor(Actor actor) {
        return new AuthorizedClient(actor);
    }

    @RequiredArgsConstructor
    private class AuthorizedClient implements AuthorizedAccess {
        private final Actor actor;

        public UUID userId() { return actor.getId(); }

        public void require(String role) { actor.require(role); }

        public void checkAccess(UUID projectId, String permission) {
            projects.checkAccess(projectId, permission, actor.getAuthorization());
        }

        public UUID experimentProject(UUID experimentId) {
            return projects.experiment(experimentId, actor.getAuthorization()).projectId();
        }

        public AuthorizedAccess.Artifact load(UUID artifactId) {
            var artifact = tracking.artifact(artifactId, actor.getAuthorization());
            return new AuthorizedAccess.Artifact(artifact.experimentId(), artifact.type(), artifact.runStatus());
        }
    }
}
