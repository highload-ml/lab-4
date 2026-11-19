package ru.itmo.highload_ml.files.storage;

import java.net.URI;
import java.nio.ByteBuffer;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import ru.itmo.highload_ml.files.application.port.ObjectStorage;
import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.model.ListMultipartUploadsResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

@Component
class S3Storage implements ObjectStorage, AutoCloseable {
    private final S3AsyncClient s3;
    private final String bucket;

    S3Storage(@Value("${app.s3.endpoint:}") String endpoint, @Value("${app.s3.region:us-east-1}") String region,
              @Value("${app.s3.bucket:ml-artifacts}") String bucket, @Value("${app.s3.path-style:true}") boolean pathStyle,
              @Value("${app.files.transfer-timeout:2m}") Duration timeout) {
        this.bucket = bucket;
        var builder = S3AsyncClient.builder().region(Region.of(region)).forcePathStyle(pathStyle)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
                .overrideConfiguration(c -> c.apiCallTimeout(timeout)
                        .apiCallAttemptTimeout(timeout.dividedBy(2)))
                .multipartEnabled(true);
        if (!endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        this.s3 = builder.build();
    }

    @Override
    public Mono<Void> write(String key, String type, Flux<ByteBuffer> content) {
        // Break synchronous demand between the SDK multipart splitter and the HTTP body.
        var body = AsyncRequestBody.fromPublisher(content.publishOn(Schedulers.boundedElastic(), 1));
        return Mono.fromFuture(() -> s3.putObject(r -> r.bucket(bucket).key(key).contentType(type), body))
                .onErrorMap(this::storageError).then();
    }

    @Override
    public Flux<ByteBuffer> read(String key) {
        var request = GetObjectRequest.builder().bucket(bucket).key(key).build();
        return Mono.fromFuture(() -> s3.getObject(request, AsyncResponseTransformer.toPublisher()))
                .flatMapMany(Flux::from).onErrorMap(this::storageError);
    }

    @Override
    public Mono<Void> discard(String key) {
        return Flux.defer(() -> Flux.from(s3.listMultipartUploadsPaginator(r -> r.bucket(bucket).prefix(key))))
                .concatMapIterable(ListMultipartUploadsResponse::uploads)
                .filter(upload -> key.equals(upload.key()))
                .concatMap(upload -> Mono.fromFuture(() -> s3.abortMultipartUpload(r -> r.bucket(bucket)
                        .key(key).uploadId(upload.uploadId()))))
                .then(Mono.fromFuture(() -> s3.deleteObject(r -> r.bucket(bucket).key(key)))).then();
    }

    private Throwable storageError(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ResponseStatusException) return cause;
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Object storage is unavailable", error);
    }

    @Override
    public void close() {
        s3.close();
    }
}
