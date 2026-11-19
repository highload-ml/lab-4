package ru.itmo.highload_ml.tracking.service;
import java.util.UUID;
import static ru.itmo.highload_ml.tracking.TestActor.ACTOR;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import ru.itmo.highload_ml.tracking.repository.*;
import ru.itmo.highload_ml.tracking.mapper.ArtifactMapper;
import ru.itmo.highload_ml.tracking.model.*;
import ru.itmo.highload_ml.tracking.api.dto.*;
import ru.itmo.highload_ml.tracking.exception.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.*;
@ExtendWith(MockitoExtension.class)
class ArtifactServiceTest extends ServiceTestSupport {
    @Mock RunRepository runs;
    @Mock ArtifactRepository artifacts;
    @Mock RunService runService;
    @Mock ru.itmo.highload_ml.tracking.port.FileMetadata files;
    ArtifactService service;
    UUID id = UUID.randomUUID();
    CreateArtifactRequest request = new CreateArtifactRequest("model", ArtifactType.MODEL, "models/a.bin", 42L, null);
    @BeforeEach void setup() { service = new ArtifactService(runs, artifacts, new ArtifactMapper(), transactions, runService, files); lenient().when(runService.requireWrite(id, ACTOR)).thenReturn(Mono.just(UUID.randomUUID())); }
    Run run(RunStatus status) { Run run = new Run(UUID.randomUUID(), UUID.randomUUID(), "run"); run.setId(id); run.setStatus(status); return run; }
    @Test void rejectsNonRunningRun() {
        when(runs.lockById(id)).thenReturn(Mono.just(run(RunStatus.CREATED)));
        StepVerifier.create(service.register(id, request, ACTOR)).expectError(RunNotAcceptingArtifactsException.class).verify();
        verifyNoInteractions(artifacts);
    }
    @Test void rejectsUnknownRun() {
        when(runs.lockById(id)).thenReturn(Mono.empty());
        StepVerifier.create(service.register(id, request, ACTOR)).expectError(RunNotFoundException.class).verify();
    }
    @Test void registersMetadata() {
        when(runs.lockById(id)).thenReturn(Mono.just(run(RunStatus.RUNNING)));
        when(artifacts.save(any())).thenAnswer(call -> { Artifact a = call.getArgument(0); a.setId(UUID.randomUUID()); return Mono.just(a); });
        StepVerifier.create(service.register(id, request, ACTOR)).assertNext(a -> {
            assertThat(a.type()).isEqualTo(ArtifactType.MODEL); assertThat(a.path()).isEqualTo("models/a.bin");
        }).verifyComplete();
    }
    @Test void internalDetailsIncludeSourceRunState() {
        UUID artifactId = UUID.randomUUID();
        Artifact artifact = new Artifact(id, "model", ArtifactType.MODEL, "a", 1);
        when(artifacts.findById(artifactId)).thenReturn(Mono.just(artifact));
        when(runService.requireRun(id, ACTOR)).thenReturn(Mono.just(run(RunStatus.COMPLETED)));
        StepVerifier.create(service.details(artifactId, ACTOR)).assertNext(details -> {
            assertThat(details.runStatus()).isEqualTo(RunStatus.COMPLETED); assertThat(details.type()).isEqualTo(ArtifactType.MODEL);
        }).verifyComplete();
    }
    @Test void scopesReadsToRun() {
        UUID artifactId = UUID.randomUUID();
        when(runService.requireRun(id, ACTOR)).thenReturn(Mono.just(run(RunStatus.RUNNING)));
        when(artifacts.findByIdAndRunId(artifactId, id)).thenReturn(Mono.empty());
        StepVerifier.create(service.getById(id, artifactId, ACTOR)).expectError(ArtifactNotFoundException.class).verify();
    }
    @Test void listsAndCounts() {
        var page = PageRequest.of(1, 1, Sort.by("createdAt", "id"));
        when(runService.requireRun(id, ACTOR)).thenReturn(Mono.just(run(RunStatus.RUNNING)));
        when(artifacts.countByRunId(id)).thenReturn(Mono.just(2L));
        when(artifacts.findByRunId(id, page)).thenReturn(Flux.just(new Artifact(id, "model", ArtifactType.MODEL, "a", 1)));
        var total = new java.util.concurrent.atomic.AtomicLong();
        StepVerifier.create(service.findAll(id, page, ACTOR, total::set)).expectNextCount(1).verifyComplete();
        assertThat(total.get()).isEqualTo(2);
        verify(runService, times(1)).requireRun(id, ACTOR);
    }
}
