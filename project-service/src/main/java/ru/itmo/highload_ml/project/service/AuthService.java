package ru.itmo.highload_ml.project.service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import ru.itmo.highload_ml.project.application.AuthenticateUser;
import ru.itmo.highload_ml.project.repository.UserRepository;

@Service
@Profile("!bootstrap & !recover-supervisor")
public class AuthService {
    private final AuthenticateUser authenticate;
    private final JwtEncoder encoder;
    private final String issuer;

    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder encoder,
                       @Value("${security.jwt.issuer:highload-ml}") String issuer) {
        this.encoder = encoder;
        this.issuer = issuer;
        this.authenticate = new AuthenticateUser(nickname -> users.findByNickname(nickname).map(user ->
                new AuthenticateUser.Account(new AuthenticateUser.Identity(user.getId(), user.getRole()),
                        user.getPasswordHash(), user.isPasswordResetRequired())),
                (password, hash) -> matches(passwords, password, hash),
                passwords.encode(UUID.randomUUID().toString()));
    }

    private static boolean matches(PasswordEncoder passwords, String password, String hash) {
        try {
            return passwords.matches(password, hash);
        } catch (IllegalArgumentException invalidHash) {
            return false;
        }
    }

    public TokenResponse login(String nickname, String password) {
        var identity = authenticate.verify(nickname, password)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(identity.id().toString()).issuer(issuer)
                .audience(List.of("highload-ml-api")).issuedAt(now).expiresAt(now.plusSeconds(900))
                .id(UUID.randomUUID().toString()).claim("roles", List.of(identity.role().name())).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", 900);
    }
    public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
        @Override public String toString() { return "TokenResponse[redacted]"; }
    }
}
