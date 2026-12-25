package com.hrroundtrainer.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI hrRoundTrainerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("HR Round Trainer API")
                        .version("v1")
                        .description("""
                                Practice HR interview questions and get feedback.
                                Authentication uses a JWT in an HttpOnly cookie.
                                For write requests, send the value of the XSRF-TOKEN cookie in the X-XSRF-TOKEN header."""))
                .components(new Components().addSecuritySchemes("jwtCookie",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JWT")));
    }
}
