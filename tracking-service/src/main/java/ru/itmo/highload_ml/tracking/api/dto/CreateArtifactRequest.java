package ru.itmo.highload_ml.tracking.api.dto;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ru.itmo.highload_ml.tracking.model.ArtifactType;

public record CreateArtifactRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull ArtifactType type,
        @Size(max = 2048) String path,
        @PositiveOrZero Long sizeBytes,
        UUID fileId
) {
    @AssertTrue(message = "Provide fileId or both path and sizeBytes")
    @JsonIgnore
    public boolean isSourceValid() {
        return fileId != null ? path == null && sizeBytes == null
                : path != null && !path.isBlank() && sizeBytes != null;
    }
}
