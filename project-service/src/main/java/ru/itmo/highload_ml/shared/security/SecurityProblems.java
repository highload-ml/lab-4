package ru.itmo.highload_ml.shared.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

import ru.itmo.highload_ml.security.SecurityErrors;

public final class SecurityProblems {
    private SecurityProblems() { }
    public static void write(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        if (status == 401) response.setHeader("WWW-Authenticate", "Bearer");
        response.getWriter().write(SecurityErrors.json(status));
    }
}
