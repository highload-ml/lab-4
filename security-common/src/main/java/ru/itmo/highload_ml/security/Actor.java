package ru.itmo.highload_ml.security;

import java.util.Set;
import java.util.UUID;

import lombok.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;

@Value
public class Actor {
    UUID id;
    Set<String> roles;
    @lombok.ToString.Exclude String authorization;

    public static Actor from(Jwt jwt) {
        return new Actor(UUID.fromString(jwt.getSubject()), Set.copyOf(jwt.getClaimAsStringList("roles")),
                "Bearer " + jwt.getTokenValue());
    }
    public boolean supervisor() { return roles.contains("SUPERVISOR"); }
    public void require(String role) {
        if (!supervisor() && !roles.contains(role)) throw new AccessDeniedException("Insufficient role");
    }
}
