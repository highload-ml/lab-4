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

import ru.itmo.highload_ml.project.repository.UserRepository;

@Service
@Profile("!bootstrap & !recover-supervisor")
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final String issuer;
    private final String dummyHash;
    public AuthService(UserRepository users, PasswordEncoder passwords, JwtEncoder encoder,
                       @Value("${security.jwt.issuer:highload-ml}") String issuer) {
        this.users = users; this.passwords = passwords; this.encoder = encoder; this.issuer = issuer;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }
    public TokenResponse login(String nickname, String password) {
        var user = users.findByNickname(nickname).orElse(null);
        String hash = user == null || user.isPasswordResetRequired() ? dummyHash : user.getPasswordHash();
        boolean matches;
        try { matches = passwords.matches(password, hash); }
        catch (IllegalArgumentException e) { matches = false; }
        if (!matches || user == null || user.isPasswordResetRequired()) throw new BadCredentialsException("Invalid credentials");
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(user.getId().toString()).issuer(issuer)
                .audience(List.of("highload-ml-api")).issuedAt(now).expiresAt(now.plusSeconds(900))
                .id(UUID.randomUUID().toString()).claim("roles", List.of(user.getRole().name())).build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", 900);
    }
    public record TokenResponse(String accessToken, String tokenType, long expiresIn) {
        @Override public String toString() { return "TokenResponse[redacted]"; }
    }
}
