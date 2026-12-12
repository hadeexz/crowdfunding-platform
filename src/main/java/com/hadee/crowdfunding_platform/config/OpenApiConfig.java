package com.hadee.crowdfunding_platform.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI giveLivesOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("GiveLives API")
                        .version("1.0")
                        .description("Crowdfunding backend with goal, deadline and automatic refunds. "
                                + "Payments use a mock gateway, so no real money moves."))
                // Describes how we log in: a JWT sent as a Bearer token
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                // Tells Swagger to send that token with requests
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}