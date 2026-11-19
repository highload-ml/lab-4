package ru.itmo.highload_ml.tracking.client;

import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(name = "project-service", url = "${app.project-service.url:}")
public interface ProjectClient {
    @GetMapping("/internal/experiments/{id}")
    ExperimentDetails experiment(@PathVariable("id") UUID id, @RequestHeader("Authorization") String authorization);

    @GetMapping("/internal/projects/{projectId}/access")
    void checkAccess(@PathVariable("projectId") UUID projectId, @RequestParam("permission") String permission,
                     @RequestHeader("Authorization") String authorization);

    record ExperimentDetails(UUID id, UUID projectId, boolean active) { }
}
