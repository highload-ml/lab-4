package ru.itmo.highload_ml.shared.security;

import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

@Component("currentUser")
public class CurrentUser {
    public UUID id() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) throw new AuthenticationCredentialsNotFoundException("Authentication required");
        try { return UUID.fromString(auth.getName()); }
        catch (IllegalArgumentException e) { throw new AuthenticationCredentialsNotFoundException("Invalid subject"); }
    }
    public boolean hasRole(String role) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
    public boolean supervisor() { return hasRole("SUPERVISOR"); }
}
