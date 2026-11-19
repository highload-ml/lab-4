package ru.itmo.highload_ml.tracking.api;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import ru.itmo.highload_ml.security.Actor;
import ru.itmo.highload_ml.tracking.service.ArtifactService;

@Hidden
@RestController
@RequestMapping("/internal/artifacts")
@RequiredArgsConstructor
public class InternalArtifactController {
    private final ArtifactService service;
    @GetMapping("/{id}")
    public Mono<ArtifactService.ArtifactDetails> details(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) { return service.details(id, Actor.from(jwt)); }
}
