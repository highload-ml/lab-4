package ru.itmo.highload_ml.files;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import ru.itmo.highload_ml.files.application.FileMetadata;
import ru.itmo.highload_ml.files.application.FileService;
import ru.itmo.highload_ml.files.application.port.FileMetadataStore;
import ru.itmo.highload_ml.files.application.port.ObjectStorage;
import ru.itmo.highload_ml.files.application.port.ProjectAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class FileServiceTest {
    private final FileMetadataStore metadata = mock(FileMetadataStore.class);
    private final ObjectStorage storage = mock(ObjectStorage.class);
    private final FileService service = new FileService(metadata, storage, mock(ProjectAccess.class),
            DataSize.ofBytes(4), Duration.ofSeconds(1));
    private final FileMetadata pending = new FileMetadata(UUID.randomUUID(), UUID.randomUUID(), "file",
            "application/octet-stream", null);

    @Test
    void completesMetadataWithActualSizeAfterObjectWrite() {
        prepareWrite();
        var ready = new FileMetadata(pending.fileId(), pending.projectId(), pending.fileName(), pending.contentType(), 3L);
        when(metadata.complete(pending.fileId(), 3)).thenReturn(Mono.just(ready));

        StepVerifier.create(upload(3)).expectNext(ready).verifyComplete();
        var calls = inOrder(storage, metadata);
        calls.verify(storage).write(eq(pending.objectKey()), eq(pending.contentType()), any());
        calls.verify(metadata).complete(pending.fileId(), 3);
    }

    @Test
    void retainsPendingMetadataWhenUploadExceedsLimit() {
        prepareWrite();

        StepVerifier.create(upload(5)).expectErrorSatisfies(error ->
                assertThat(((ResponseStatusException) error).getStatusCode()).isEqualTo(HttpStatus.CONTENT_TOO_LARGE))
                .verify();
        verify(metadata, never()).complete(any(), anyLong());
    }

    private void prepareWrite() {
        when(metadata.createPending(pending.projectId(), pending.fileName(), pending.contentType()))
                .thenReturn(Mono.just(pending));
        when(storage.write(eq(pending.objectKey()), eq(pending.contentType()), any()))
                .thenAnswer(call -> call.<Flux<ByteBuffer>>getArgument(2).then());
    }

    private Mono<FileMetadata> upload(int bytes) {
        return service.upload(pending.projectId(), new FileService.Upload(pending.fileName(),
                pending.contentType(), Flux.just(ByteBuffer.allocate(bytes))));
    }
}
