package ru.itmo.highload_ml.shared.security;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import ru.itmo.highload_ml.project.application.PasswordPolicy;

public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {
    public boolean isValid(String value, ConstraintValidatorContext context) { return valid(value); }
    public static boolean valid(String value) {
        return PasswordPolicy.valid(value);
    }
}
