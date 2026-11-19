package ru.itmo.highload_ml.shared.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

import ru.itmo.highload_ml.security.JwtSupport;

@Configuration(proxyBeanMethods = false)
@Profile("!bootstrap & !recover-supervisor")
@EnableMethodSecurity
@EnableWebSecurity
public class SecurityConfig {


    @Bean JwtDecoder jwtDecoder(@Value("${security.jwt.public-key}") Resource key,
            @Value("${security.jwt.issuer:highload-ml}") String issuer) throws Exception {
        var decoder = NimbusJwtDecoder.withPublicKey(JwtSupport.publicKey(key)).build();
        decoder.setJwtValidator(JwtSupport.validator(issuer));
        return decoder;
    }

    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable())
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(c -> c
                    .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                            "/actuator/health", "/actuator/health/readiness", "/actuator/health/liveness").permitAll()
                    .requestMatchers("/actuator/**").denyAll().anyRequest().authenticated())
                .oauth2ResourceServer(c -> c.jwt(j -> j.jwtAuthenticationConverter(JwtSupport.authenticationConverter()))
                    .authenticationEntryPoint((req, res, e) -> SecurityProblems.write(res, 401))
                    .accessDeniedHandler((req, res, e) -> SecurityProblems.write(res, 403)))
                .exceptionHandling(c -> c.authenticationEntryPoint((req, res, e) -> SecurityProblems.write(res, 401))
                    .accessDeniedHandler((req, res, e) -> SecurityProblems.write(res, 403))).build();
    }
}
