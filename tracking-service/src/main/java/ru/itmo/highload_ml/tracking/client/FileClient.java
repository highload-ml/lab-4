package ru.itmo.highload_ml.tracking.client;

import java.util.UUID;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "file-service", url = "${app.file-service.url:}")
public interface FileClient {
    @GetMapping("/internal/projects/{projectId}/files/{fileId}")
    Details details(@PathVariable("projectId") UUID projectId, @PathVariable("fileId") UUID fileId,
                    @RequestHeader("Authorization") String authorization);

    record Details(UUID fileId, UUID projectId, long sizeBytes) { }
}
