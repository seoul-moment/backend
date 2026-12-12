package com.momentseoul.momentseoul.global.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true", matchIfMissing = true)
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";
    public static final String LATITUDE_HEADER = "latitudeHeader";
    public static final String LONGITUDE_HEADER = "longitudeHeader";

    @Bean
    public OpenAPI openAPI() {
        SecurityScheme bearerAuthScheme = new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("JWT Access Token을 입력하세요 (Bearer 접두사 제외)");

        SecurityScheme latitudeHeaderScheme = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name("X-Latitude")
                .description("현재 위치 위도 (예: 37.4979)");

        SecurityScheme longitudeHeaderScheme = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name("X-Longitude")
                .description("현재 위치 경도 (예: 127.0276)");

        SecurityRequirement securityRequirement = new SecurityRequirement()
                .addList(BEARER_AUTH)
                .addList(LATITUDE_HEADER)
                .addList(LONGITUDE_HEADER);

        return new OpenAPI()
                .info(new Info()
                        .title("Moment Seoul API")
                        .description("현장 GPS 인증 기반 실시간 동네 피드 및 AI 로컬 인사이트 SNS 백엔드 API")
                        .version("v1"))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH, bearerAuthScheme)
                        .addSecuritySchemes(LATITUDE_HEADER, latitudeHeaderScheme)
                        .addSecuritySchemes(LONGITUDE_HEADER, longitudeHeaderScheme))
                .addSecurityItem(securityRequirement);
    }
}
