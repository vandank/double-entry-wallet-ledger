package com.vandank.wallet.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * OpenAPI description served at /v3/api-docs, rendered by Swagger UI at /swagger-ui.html.
 * Declares the JWT bearer scheme so the UI's "Authorize" button can attach the token.
 */
@Configuration
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI walletOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Mini Digital Wallet & Ledger API")
                        .version("1.0")
                        .description("""
                                Double-entry wallet ledger: deposits, withdrawals and transfers with \
                                idempotency keys, row-level locking and an append-only ledger.

                                1. `POST /api/auth/signup`, then `POST /api/auth/login` to get a token.
                                2. Click **Authorize** and paste the `accessToken`.
                                3. Money-moving POSTs need a unique `Idempotency-Key` header \
                                (re-sending the same key returns the original result)."""))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
