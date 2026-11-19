package ru.itmo.highload_ml.files.application;

import java.util.UUID;

public record FileMetadata(UUID fileId, UUID projectId, String fileName, String contentType, Long sizeBytes) {
    public String objectKey() {
        return "projects/" + projectId + "/files/" + fileId;
    }
}
