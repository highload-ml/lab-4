package ru.itmo.highload_ml.security;

import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JwtSupport {
    public static RSAPublicKey publicKey(Resource resource) throws IOException {
        try (var input = resource.getInputStream()) { return RsaKeyConverters.x509().convert(input); }
    }

    public static OAuth2TokenValidator<Jwt> validator(String issuer) {
        return new DelegatingOAuth2TokenValidator<>(new JwtTimestampValidator(Duration.ZERO),
                new JwtIssuerValidator(issuer), jwt -> {
                    try {
                        UUID.fromString(jwt.getSubject());
                        if (jwt.getExpiresAt() != null && jwt.getIssuedAt() != null
                                && jwt.getAudience().contains("highload-ml-api")) return OAuth2TokenValidatorResult.success();
                    } catch (RuntimeException ignored) { }
                    return invalid();
                });
    }

    public static OAuth2TokenValidatorResult validateRole(Jwt jwt) {
        try {
            var roles = jwt.getClaimAsStringList("roles");
            if (roles != null && roles.size() == 1
                    && Set.of("SUPERVISOR", "ML_ENGINEER", "REVIEWER").contains(roles.getFirst()))
                return OAuth2TokenValidatorResult.success();
        } catch (RuntimeException ignored) { }
        return invalid();
    }

    public static NimbusReactiveJwtDecoder reactiveDecoder(Resource key, String issuer) throws IOException {
        var decoder = NimbusReactiveJwtDecoder.withPublicKey(publicKey(key)).build();
        decoder.setJwtValidator(validator(issuer));
        return decoder;
    }

    public static JwtAuthenticationConverter authenticationConverter() {
        var roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    private static OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    }
}
