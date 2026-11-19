package ru.itmo.highload_ml.registry;

import java.time.Instant;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

public final class TestTokens {
    public static String token(UUID user, String role) { return token(user, role, "highload-ml", "highload-ml-api", Instant.now().plusSeconds(900)); }
    public static String token(UUID user, String role, String issuer, String audience, Instant expires) {
        try (var pub = new ClassPathResource("keys/test-public.pem").getInputStream();
             var priv = new ClassPathResource("keys/test-private.pem").getInputStream()) {
            var key = new RSAKey.Builder(RsaKeyConverters.x509().convert(pub)).privateKey(RsaKeyConverters.pkcs8().convert(priv)).build();
            var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
            var claims = JwtClaimsSet.builder().subject(user.toString()).issuer(issuer).audience(List.of(audience))
                    .issuedAt(expires.minusSeconds(900)).expiresAt(expires).id(UUID.randomUUID().toString()).claim("roles", List.of(role)).build();
            return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
