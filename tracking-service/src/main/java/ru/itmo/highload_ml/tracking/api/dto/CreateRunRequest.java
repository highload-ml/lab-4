package ru.itmo.highload_ml.tracking.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRunRequest(@NotBlank @Size(max = 100) String name) { }
