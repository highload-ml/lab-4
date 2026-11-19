package ru.itmo.highload_ml.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;

@EnableWebFluxSecurity
public class ReactiveApiSecurity {
    @Bean ReactiveJwtDecoder jwtDecoder(@Value("${security.jwt.public-key}") Resource key,
            @Value("${security.jwt.issuer:highload-ml}") String issuer) throws Exception {
        var decoder = JwtSupport.reactiveDecoder(key, issuer);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtSupport.validator(issuer), JwtSupport::validateRole));
        return decoder;
    }

    @Bean SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http.csrf(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable())
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
                .requestCache(c -> c.requestCache(NoOpServerRequestCache.getInstance()))
                .authorizeExchange(c -> c.pathMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                        "/webjars/**", "/actuator/health", "/actuator/health/readiness", "/actuator/health/liveness").permitAll()
                        .pathMatchers("/actuator/**").denyAll().anyExchange().authenticated())
                .oauth2ResourceServer(c -> c.jwt(j -> j.jwtAuthenticationConverter(new ReactiveJwtAuthenticationConverterAdapter(JwtSupport.authenticationConverter())))
                        .authenticationEntryPoint((e, x) -> SecurityErrors.write(e, 401)).accessDeniedHandler((e, x) -> SecurityErrors.write(e, 403)))
                .exceptionHandling(c -> c.authenticationEntryPoint((e, x) -> SecurityErrors.write(e, 401))
                        .accessDeniedHandler((e, x) -> SecurityErrors.write(e, 403))).build();
    }

}
