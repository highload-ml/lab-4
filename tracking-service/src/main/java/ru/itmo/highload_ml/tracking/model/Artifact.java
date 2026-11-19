package ru.itmo.highload_ml.tracking.model;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

@Getter
@Setter
@NoArgsConstructor
@Table("artifacts")
public class Artifact {
    @Id
    private UUID id;
    private UUID runId;
    private String name;
    private ArtifactType type;
    private String path;
    private UUID fileId;
    private long sizeBytes;
    private Instant createdAt;

    public Artifact(UUID runId, String name, ArtifactType type, String path, long sizeBytes) {
        this(runId, name, type, path, sizeBytes, null);
    }

    public Artifact(UUID runId, String name, ArtifactType type, String path, long sizeBytes, UUID fileId) {
        this.runId = runId;
        this.name = name;
        this.type = type;
        this.path = path;
        this.sizeBytes = sizeBytes;
        this.fileId = fileId;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
