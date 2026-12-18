package com.scwms.common.openapi;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Shared OpenAPI 3 / Swagger UI configuration inherited by all SCWMS Spring MVC microservices.
 * Adds Bearer JWT authorization for Keycloak tokens and keeps requests on the active host (API Gateway).
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME_NAME = "bearerAuth";

    @Bean
    @ConditionalOnMissingBean(OpenAPI.class)
    public OpenAPI scwmsOpenApi(
            @Value("${spring.application.name:scwms-service}") String applicationName,
            @Value("${scwms.openapi.version:v1}") String apiVersion
    ) {
        SecurityScheme bearerScheme = new SecurityScheme()
                .name(BEARER_SCHEME_NAME)
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("Paste a Keycloak access token (without the 'Bearer ' prefix).");

        return new OpenAPI()
                .info(new Info()
                        .title("SCWMS - " + applicationName)
                        .version(apiVersion)
                        .description("REST API documentation for " + applicationName))
                .servers(List.of(
                        new Server()
                                .url("/")
                                .description("Active Host (API Gateway / Direct)")
                ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(BEARER_SCHEME_NAME, bearerScheme));
    }
}