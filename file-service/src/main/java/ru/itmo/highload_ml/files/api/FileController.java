package ru.itmo.highload_ml.files.api;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePartEvent;
import org.springframework.http.codec.multipart.PartEvent;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.FileMetadata;
import ru.itmo.highload_ml.files.application.FileService;

@RestController
@RequiredArgsConstructor
class FileController {
    private final FileService files;

    @PostMapping(path = "/api/v1/projects/{projectId}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
            content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                    schema = @Schema(implementation = UploadForm.class))))
    Mono<UploadResponse> upload(@PathVariable UUID projectId, @AuthenticationPrincipal Jwt jwt,
                                @RequestBody Flux<PartEvent> request) {
        return files.requireWrite(projectId, authorization(jwt)).then(Mono.defer(() ->
                request.switchOnFirst((first, events) -> {
                    if (!first.hasValue()) return events.then(Mono.error(invalidUpload()));
                    if (!(first.get() instanceof FilePartEvent file) || !valid(file)) {
                        return events.take(1).doOnNext(FileController::release).then(Mono.error(invalidUpload()));
                    }
                    MediaType type = file.headers().getContentType();
                    String contentType = type == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : type.toString();
                    return files.upload(projectId, new FileService.Upload(file.filename(), contentType, bytes(events)))
                            .map(saved -> new UploadResponse(saved.fileId(), saved.fileName(),
                                    saved.contentType(), saved.sizeBytes()));
                }).doOnDiscard(PartEvent.class, FileController::release).single()));
    }

    private static boolean valid(FilePartEvent file) {
        String name = file.filename();
        var type = file.headers().getContentType();
        return "file".equals(file.name()) && !name.isBlank() && name.length() <= 255
                && name.chars().noneMatch(Character::isISOControl) && (type == null || type.toString().length() <= 255);
    }

    private static Flux<ByteBuffer> bytes(Flux<PartEvent> events) {
        return Flux.defer(() -> {
            boolean[] finished = {false};
            return events.handle((event, sink) -> {
                DataBuffer buffer = event.content();
                try {
                    if (finished[0]) {
                        sink.error(invalidUpload());
                    } else {
                        finished[0] = event.isLast();
                        byte[] copy = new byte[buffer.readableByteCount()];
                        buffer.read(copy);
                        if (copy.length > 0) sink.next(ByteBuffer.wrap(copy));
                    }
                } finally {
                    DataBufferUtils.release(buffer);
                }
            });
        });
    }

    @GetMapping("/api/v1/projects/{projectId}/files/{fileId}/content")
    Mono<Void> download(@PathVariable UUID projectId, @PathVariable UUID fileId,
                        @AuthenticationPrincipal Jwt jwt, ServerHttpResponse response) {
        return files.ready(projectId, fileId, authorization(jwt)).flatMap(file ->
                files.content(file).switchOnFirst((first, body) -> {
                    if (first.isOnError()) return body.then();
                    var headers = response.getHeaders();
                    headers.setContentDisposition(ContentDisposition.attachment()
                            .filename(file.fileName(), StandardCharsets.UTF_8).build());
                    headers.setContentType(MediaType.parseMediaType(file.contentType()));
                    headers.setContentLength(file.sizeBytes());
                    return response.writeWith(body.map(response.bufferFactory()::wrap)
                            .doOnDiscard(DataBuffer.class, DataBufferUtils::release));
                }).then());
    }

    @GetMapping("/internal/projects/{projectId}/files/{fileId}")
    Mono<FileMetadata> metadata(@PathVariable UUID projectId, @PathVariable UUID fileId,
                                @AuthenticationPrincipal Jwt jwt) {
        return files.ready(projectId, fileId, authorization(jwt));
    }

    private static void release(PartEvent event) {
        DataBufferUtils.release(event.content());
    }

    private static ResponseStatusException invalidUpload() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Expected one file part named file");
    }

    private static String authorization(Jwt jwt) {
        return "Bearer " + jwt.getTokenValue();
    }

    record UploadForm(@Schema(type = "string", format = "binary") String file) { }

    record UploadResponse(UUID fileId, String fileName, String contentType, long sizeBytes) { }
}
