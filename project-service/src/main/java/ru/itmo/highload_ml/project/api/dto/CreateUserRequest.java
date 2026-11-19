package ru.itmo.highload_ml.project.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

import ru.itmo.highload_ml.project.model.UserRole;
import ru.itmo.highload_ml.shared.security.ValidPassword;

public record CreateUserRequest(
        @Schema(example = "alice_ml")
        @NotBlank
        @Size(min = 3, max = 50)
        @Pattern(regexp = UserValidation.NICKNAME_PATTERN, message = UserValidation.NICKNAME_MESSAGE)
        String nickname,

        @Schema(example = "s3cure-Passw0rd", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @ValidPassword
        String password,

        @NotNull
        UserRole role
) {
    @Override public String toString() { return "CreateUserRequest[redacted]"; }
}
