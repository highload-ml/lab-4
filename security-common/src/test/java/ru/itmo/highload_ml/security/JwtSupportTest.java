package ru.itmo.highload_ml.security;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import static org.assertj.core.api.Assertions.*;

class JwtSupportTest {
    private Jwt jwt(Consumer<Jwt.Builder> customize) {
        var builder = Jwt.withTokenValue("secret-token").header("alg", "RS256")
                .subject(UUID.randomUUID().toString()).claim("iss", "highload-ml")
                .claim("aud", List.of("highload-ml-api")).claim("roles", List.of("ML_ENGINEER"))
                .issuedAt(Instant.now().minusSeconds(60)).expiresAt(Instant.now().plusSeconds(900));
        customize.accept(builder);
        return builder.build();
    }

    @Test void acceptsTheIssuedClaimsAndMapsRoles() {
        var token = jwt(b -> {});
        assertThat(JwtSupport.validator("highload-ml").validate(token).hasErrors()).isFalse();
        assertThat(JwtSupport.validateRole(token).hasErrors()).isFalse();
        assertThat(JwtSupport.authenticationConverter().convert(token).getAuthorities())
                .filteredOn(authority -> authority.getAuthority().startsWith("ROLE_"))
                .extracting("authority").containsExactly("ROLE_ML_ENGINEER");
    }

    @Test void rejectsWrongIssuerAudienceSubjectAndExpiredTokens() {
        var validator = JwtSupport.validator("highload-ml");
        for (Jwt token : List.of(jwt(b -> b.claim("iss", "other")), jwt(b -> b.claim("aud", List.of("other"))),
                jwt(b -> b.subject("invalid")), jwt(b -> b.expiresAt(Instant.now().minusSeconds(1))),
                jwt(b -> b.claims(c -> c.remove("exp"))), jwt(b -> b.claims(c -> c.remove("iat")))))
            assertThat(validator.validate(token).hasErrors()).isTrue();
    }

    @Test void rejectsMissingUnknownOrMultipleRoles() {
        for (Jwt token : List.of(jwt(b -> b.claims(c -> c.remove("roles"))),
                jwt(b -> b.claim("roles", List.of("ADMIN"))), jwt(b -> b.claim("roles", List.of("SUPERVISOR", "ML_ENGINEER")))))
            assertThat(JwtSupport.validateRole(token).hasErrors()).isTrue();
    }

    @Test void actorKeepsTheAuthenticatedIdentityButRedactsTheBearer() {
        var token = jwt(b -> {});
        var actor = Actor.from(token);
        assertThat(actor.getId().toString()).isEqualTo(token.getSubject());
        assertThat(actor.getAuthorization()).isEqualTo("Bearer secret-token");
        assertThat(actor.toString()).doesNotContain("secret-token");
        actor.require("ML_ENGINEER");
        assertThatThrownBy(() -> actor.require("REVIEWER")).isInstanceOf(AccessDeniedException.class);
        assertThat(Actor.from(jwt(b -> b.claim("roles", List.of("SUPERVISOR")))).supervisor()).isTrue();
    }
}
