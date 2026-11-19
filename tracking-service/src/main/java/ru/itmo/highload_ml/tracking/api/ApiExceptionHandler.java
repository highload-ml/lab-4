package ru.itmo.highload_ml.tracking.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ServerWebExchange;

import ru.itmo.highload_ml.shared.exception.*;

@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(Exception.class)
    public ProblemDetail handle(Exception error, ServerWebExchange exchange) {
        HttpStatus status = switch (error) {
            case AccessDeniedException ignored -> HttpStatus.FORBIDDEN;
            case AuthenticationException ignored -> HttpStatus.UNAUTHORIZED;
            case NotFoundException ignored -> HttpStatus.NOT_FOUND;
            case ConflictException ignored -> HttpStatus.CONFLICT;
            case DuplicateKeyException ignored -> HttpStatus.CONFLICT;
            case BusinessRuleViolationException ignored -> HttpStatus.UNPROCESSABLE_CONTENT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        ProblemDetail problem;
        if (error instanceof ErrorResponse response) {
            exchange.getResponse().getHeaders().putAll(response.getHeaders());
            problem = response.getBody();
        } else {
            if (status == HttpStatus.INTERNAL_SERVER_ERROR) log.error("Unexpected tracking error", error);
            problem = ProblemDetail.forStatusAndDetail(status, status == HttpStatus.INTERNAL_SERVER_ERROR
                    ? "An unexpected error occurred" : error instanceof DuplicateKeyException
                            ? "A record with these values already exists" : error.getMessage());
        }
        if (error instanceof WebExchangeBindException validation) {
            Map<String, List<String>> fields = new LinkedHashMap<>();
            validation.getFieldErrors().forEach(field -> fields.computeIfAbsent(field.getField(), key -> new ArrayList<>())
                    .add(field.getDefaultMessage() == null ? "Invalid value" : field.getDefaultMessage()));
            problem.setDetail("Request validation failed");
            problem.setProperty("validationErrors", fields);
        }
        if (problem.getStatus() == 401) exchange.getResponse().getHeaders().set("WWW-Authenticate", "Bearer");
        problem.setInstance(exchange.getRequest().getURI());
        exchange.getResponse().setStatusCode(HttpStatusCode.valueOf(problem.getStatus()));
        return problem;
    }
}
