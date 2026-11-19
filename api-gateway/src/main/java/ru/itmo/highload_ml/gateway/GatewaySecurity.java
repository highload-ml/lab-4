package ru.itmo.highload_ml.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;

import ru.itmo.highload_ml.security.JwtSupport;
import ru.itmo.highload_ml.security.SecurityErrors;

@Configuration(proxyBeanMethods = false)
public class GatewaySecurity {
    @Bean ReactiveJwtDecoder jwtDecoder(@Value("${security.jwt.public-key}") Resource key,
            @Value("${security.jwt.issuer:highload-ml}") String issuer) throws Exception {
        return JwtSupport.reactiveDecoder(key, issuer);
    }
    @Bean SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http.csrf(c -> c.disable()).httpBasic(c -> c.disable()).formLogin(c -> c.disable())
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(c -> c.requestCache(NoOpServerRequestCache.getInstance()))
                .authorizeExchange(c -> c
                    .pathMatchers("/internal/**", "/api/v1/internal/**", "/project-service/internal/**").denyAll()
                    .pathMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                    .pathMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/webjars/**",
                            "/actuator/health", "/actuator/health/readiness", "/actuator/health/liveness").permitAll()
                    .pathMatchers("/actuator/**").denyAll().anyExchange().authenticated())
                .oauth2ResourceServer(c -> c.jwt(j -> {}).authenticationEntryPoint((e, x) -> SecurityErrors.write(e, 401))
                    .accessDeniedHandler((e, x) -> SecurityErrors.write(e, 403)))
                .exceptionHandling(c -> c.authenticationEntryPoint((e, x) -> SecurityErrors.write(e, 401))
                    .accessDeniedHandler((e, x) -> SecurityErrors.write(e, 403))).build();
    }
}
