package ru.itmo.highload_ml.project.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import ru.itmo.highload_ml.project.api.dto.UserResponse;
import ru.itmo.highload_ml.project.service.AuthService;
import ru.itmo.highload_ml.project.service.UserService;
import ru.itmo.highload_ml.shared.security.CurrentUser;

@RestController
@Profile("!bootstrap & !recover-supervisor")
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;
    private final UserService users;
    private final CurrentUser currentUser;

    @PostMapping("/login")
    @io.swagger.v3.oas.annotations.Operation(security = {})
    public ResponseEntity<AuthService.TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(auth.login(request.nickname(), request.password()));
    }
    @GetMapping("/me") public UserResponse me() { return users.getById(currentUser.id()); }
    public record LoginRequest(@NotBlank @Size(max = 50) String nickname, @NotBlank @Size(max = 1024) String password) {
        @Override public String toString() { return "LoginRequest[redacted]"; }
    }
}
