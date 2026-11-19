package ru.itmo.highload_ml.shared.config;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    @Test
    void providesCommonApiMetadata() {
        OpenAPI openApi = new OpenApiConfig().highloadMlOpenApi();

        assertThat(openApi.getInfo()).isNotNull();
        assertThat(openApi.getInfo().getTitle()).isEqualTo("Experiment Tracking Platform API");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("v1");
        assertThat(openApi.getInfo().getDescription())
                .isEqualTo("REST API for projects, experiment tracking and model registry");
    }
    @Test
    void documentsBearerAndLeavesLoginPublic() {
        var config = new OpenApiConfig();
        OpenAPI api = config.highloadMlOpenApi();
        assertThat(api.getComponents().getSecuritySchemes().get("bearerAuth").getScheme()).isEqualTo("bearer");
        api.setPaths(new io.swagger.v3.oas.models.Paths().addPathItem("/api/v1/auth/login",
                new io.swagger.v3.oas.models.PathItem().post(new io.swagger.v3.oas.models.Operation())));
        config.publicLoginOperation().customise(api);
        assertThat(api.getPaths().get("/api/v1/auth/login").getPost().getSecurity()).isEmpty();
    }
}
