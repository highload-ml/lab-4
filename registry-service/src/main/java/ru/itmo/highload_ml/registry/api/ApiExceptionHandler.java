package ru.itmo.highload_ml.registry.api;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.dao.DataIntegrityViolationException;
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
        while (error instanceof NoFallbackAvailableException && error.getCause() instanceof Exception cause) error = cause;
        var problem = problemFor(error, exchange);
        if (error instanceof WebExchangeBindException validation) addValidationErrors(problem, validation);
        if (problem.getStatus() == 401) exchange.getResponse().getHeaders().set("WWW-Authenticate", "Bearer");
        problem.setInstance(exchange.getRequest().getURI());
        exchange.getResponse().setStatusCode(HttpStatusCode.valueOf(problem.getStatus()));
        return problem;
    }

    private ProblemDetail problemFor(Exception error, ServerWebExchange exchange) {
        if (error instanceof DataIntegrityViolationException integrity
                && integrity.getMostSpecificCause() instanceof SQLException sql && "23505".equals(sql.getSQLState()))
            return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "A record with these values already exists");
        if (error instanceof ErrorResponse response) {
            exchange.getResponse().getHeaders().putAll(response.getHeaders());
            return response.getBody();
        }
        if (error instanceof FeignException || error instanceof CallNotPermittedException) return dependencyProblem(error);
        HttpStatus status = switch (error) {
            case AccessDeniedException ignored -> HttpStatus.FORBIDDEN;
            case AuthenticationException ignored -> HttpStatus.UNAUTHORIZED;
            case NotFoundException ignored -> HttpStatus.NOT_FOUND;
            case ConflictException ignored -> HttpStatus.CONFLICT;
            case BusinessRuleViolationException ignored -> HttpStatus.UNPROCESSABLE_CONTENT;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        if (status == HttpStatus.INTERNAL_SERVER_ERROR) log.error("Unexpected registry error", error);
        return ProblemDetail.forStatusAndDetail(status,
                status == HttpStatus.INTERNAL_SERVER_ERROR ? "An unexpected error occurred" : error.getMessage());
    }

    private static ProblemDetail dependencyProblem(Exception error) {
        int upstreamStatus = error instanceof FeignException remote ? remote.status() : -1;
        HttpStatus status = switch (upstreamStatus) {
            case 401 -> HttpStatus.UNAUTHORIZED;
            case 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            case 422 -> HttpStatus.UNPROCESSABLE_CONTENT;
            default -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ProblemDetail.forStatusAndDetail(status, switch (status) {
            case UNAUTHORIZED -> "Authentication required";
            case FORBIDDEN -> "Access denied";
            case NOT_FOUND -> "Project, experiment or artifact not found";
            case UNPROCESSABLE_CONTENT -> "User is not a project member";
            default -> "A required service is unavailable";
        });
    }

    private static void addValidationErrors(ProblemDetail problem, WebExchangeBindException validation) {
        Map<String, List<String>> fields = new LinkedHashMap<>();
        validation.getFieldErrors().forEach(field -> fields.computeIfAbsent(field.getField(), key -> new ArrayList<>())
                .add(field.getDefaultMessage() == null ? "Invalid value" : field.getDefaultMessage()));
        problem.setDetail("Request validation failed");
        problem.setProperty("validationErrors", fields);
    }
}
