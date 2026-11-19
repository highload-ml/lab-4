package ru.itmo.highload_ml.shared.security;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.nio.charset.StandardCharsets;

public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {
    public boolean isValid(String value, ConstraintValidatorContext context) { return valid(value); }
    public static boolean valid(String value) {
        return value != null && !value.isBlank() && value.length() >= 8
                && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }
}
