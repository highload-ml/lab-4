package ru.itmo.highload_ml.shared.config;

import java.util.List;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    public OpenAPI highloadMlOpenApi() {
        return new OpenAPI()
                .components(new io.swagger.v3.oas.models.Components().addSecuritySchemes("bearerAuth",
                        new io.swagger.v3.oas.models.security.SecurityScheme().type(io.swagger.v3.oas.models.security.SecurityScheme.Type.HTTP)
                                .scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new io.swagger.v3.oas.models.security.SecurityRequirement().addList("bearerAuth"))
                .info(new Info()
                        .title("Experiment Tracking Platform API")
                        .version("v1")
                        .description("REST API for projects, experiment tracking and model registry"));
    }
    @Bean
    public OpenApiCustomizer publicLoginOperation() {
        return api -> {
            var path = api.getPaths().get("/api/v1/auth/login");
            if (path != null && path.getPost() != null) path.getPost().setSecurity(List.of());
        };
    }
}
