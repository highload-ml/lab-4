package ru.itmo.highload_ml.files.application.port;

import java.nio.ByteBuffer;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ObjectStorage {
    Mono<Void> write(String key, String type, Flux<ByteBuffer> content);
    Flux<ByteBuffer> read(String key);
    Mono<Void> discard(String key);
}
