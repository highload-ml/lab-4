package ru.itmo.highload_ml.shared.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration(proxyBeanMethods = false)
@Profile("!bootstrap & !recover-supervisor")
public class SigningConfig {
    @Bean JwtEncoder jwtEncoder(@Value("${security.jwt.public-key}") Resource publicKey,
                               @Value("${security.jwt.private-key}") Resource privateKey) throws Exception {
        try (var pub = publicKey.getInputStream(); var priv = privateKey.getInputStream()) {
            var key = new RSAKey.Builder(RsaKeyConverters.x509().convert(pub))
                    .privateKey(RsaKeyConverters.pkcs8().convert(priv)).build();
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        }
    }
}
