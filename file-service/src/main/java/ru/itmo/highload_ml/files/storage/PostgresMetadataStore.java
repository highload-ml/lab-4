package ru.itmo.highload_ml.files.storage;

import java.time.Instant;
import java.util.UUID;

import io.r2dbc.spi.Readable;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import ru.itmo.highload_ml.files.application.FileMetadata;
import ru.itmo.highload_ml.files.application.port.FileMetadataStore;

@Repository
@RequiredArgsConstructor
class PostgresMetadataStore implements FileMetadataStore {
    private final DatabaseClient db;

    @Override
    public Mono<FileMetadata> createPending(UUID projectId, String name, String type) {
        return db.sql("""
                INSERT INTO files (project_id, file_name, content_type) VALUES (:project, :name, :type)
                RETURNING *
                """).bind("project", projectId).bind("name", name).bind("type", type)
                .map(this::read).one();
    }

    @Override
    public Mono<FileMetadata> complete(UUID id, long size) {
        return db.sql("UPDATE files SET size_bytes = :size WHERE id = :id AND size_bytes IS NULL AND NOT cleaning RETURNING *")
                .bind("size", size).bind("id", id).map(this::read).one();
    }

    @Override
    public Mono<FileMetadata> findReady(UUID projectId, UUID id) {
        return db.sql("SELECT * FROM files WHERE project_id = :project AND id = :id AND size_bytes IS NOT NULL")
                .bind("project", projectId).bind("id", id).map(this::read).one();
    }

    @Override
    public Flux<FileMetadata> claimStale(Instant before) {
        return db.sql("""
                UPDATE files SET cleaning = true WHERE size_bytes IS NULL AND id IN (
                    SELECT id FROM files WHERE size_bytes IS NULL AND created_at < :before
                    ORDER BY created_at LIMIT 50
                ) RETURNING *
                """)
                .bind("before", before).map(this::read).all();
    }

    @Override
    public Mono<Void> deletePending(UUID id) {
        return db.sql("DELETE FROM files WHERE id = :id AND size_bytes IS NULL")
                .bind("id", id).fetch().rowsUpdated().then();
    }

    private FileMetadata read(Readable row) {
        return new FileMetadata(row.get("id", UUID.class), row.get("project_id", UUID.class),
                row.get("file_name", String.class), row.get("content_type", String.class), row.get("size_bytes", Long.class));
    }
}
