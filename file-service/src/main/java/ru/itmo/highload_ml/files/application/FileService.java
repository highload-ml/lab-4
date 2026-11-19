package ru.itmo.highload_ml.files.application;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.port.FileMetadataStore;
import ru.itmo.highload_ml.files.application.port.ObjectStorage;
import ru.itmo.highload_ml.files.application.port.ProjectAccess;

@Service
@Slf4j
public class FileService {
    private final FileMetadataStore metadata;
    private final ObjectStorage storage;
    private final ProjectAccess projects;
    private final long maxBytes;
    private final Duration transferTimeout;

    public FileService(FileMetadataStore metadata, ObjectStorage storage, ProjectAccess projects,
                       @Value("${app.files.max-size:100MB}") DataSize maxSize,
                       @Value("${app.files.transfer-timeout:2m}") Duration transferTimeout) {
        this.metadata = metadata;
        this.storage = storage;
        this.projects = projects;
        this.maxBytes = maxSize.toBytes();
        this.transferTimeout = transferTimeout;
    }

    public Mono<Void> requireWrite(UUID projectId, String authorization) {
        return projects.require(projectId, "WRITE", authorization);
    }

    public Mono<FileMetadata> upload(UUID projectId, Upload upload) {
        return metadata.createPending(projectId, upload.name(), upload.type()).flatMap(file -> {
            AtomicLong size = new AtomicLong();
            // Drain an oversized HTTP body without forwarding the excess bytes to S3.
            Flux<ByteBuffer> bytes = upload.bytes().filter(chunk -> size.addAndGet(chunk.remaining()) <= maxBytes)
                    .concatWith(Mono.defer(() -> size.get() <= maxBytes ? Mono.empty()
                            : Mono.error(new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "File is too large"))));
            return storage.write(file.objectKey(), file.contentType(), bytes).timeout(transferTimeout)
                    .onErrorMap(TimeoutException.class, error -> new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, "File upload timed out"))
                    .then(Mono.defer(() -> metadata.complete(file.fileId(), size.get())))
                    .switchIfEmpty(Mono.error(new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE, "File upload expired")));
        });
    }

    public Mono<FileMetadata> ready(UUID projectId, UUID id, String authorization) {
        return projects.require(projectId, "READ", authorization)
                .then(Mono.defer(() -> metadata.findReady(projectId, id)))
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found")));
    }

    public Flux<ByteBuffer> content(FileMetadata file) {
        return storage.read(file.objectKey());
    }

    @Scheduled(fixedDelayString = "${app.files.cleanup-delay:1m}")
    public Mono<Void> cleanInterruptedUploads() {
        return Mono.defer(() -> metadata.claimStale(Instant.now().minus(transferTimeout.multipliedBy(2)))
                .collectList().flatMapMany(Flux::fromIterable)
                .concatMap(file -> storage.discard(file.objectKey())
                        .then(metadata.deletePending(file.fileId()))
                        .doOnError(error -> log.warn("Cleanup failed for file {}", file.fileId(), error))
                        .onErrorComplete()).then());
    }

    public record Upload(String name, String type, Flux<ByteBuffer> bytes) { }
}
