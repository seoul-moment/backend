package com.momentseoul.momentseoul.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

class OpenApiConfigTest {

    private final OpenApiConfig openApiConfig = new OpenApiConfig();

    @Test
    @DisplayName("OpenAPI 빈 생성 시 API 제목, 설명, 버전 메타데이터가 설정된다.")
    void openAPI_registersApiInfo() {
        // given & when
        OpenAPI openAPI = openApiConfig.openAPI();

        // then
        assertThat(openAPI.getInfo()).isNotNull();
        assertThat(openAPI.getInfo().getTitle()).isEqualTo("Moment Seoul API");
        assertThat(openAPI.getInfo().getDescription()).isNotBlank();
        assertThat(openAPI.getInfo().getVersion()).isEqualTo("v1");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 JWT Bearer 인증 보안 스키마가 등록된다.")
    void openAPI_registersBearerJwtSecurityScheme() {
        // given & when
        OpenAPI openAPI = openApiConfig.openAPI();

        // then
        SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get(OpenApiConfig.BEARER_AUTH);
        assertThat(scheme).isNotNull();
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(scheme.getScheme()).isEqualTo("bearer");
        assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 X-Latitude 위치 헤더 스키마가 등록된다.")
    void openAPI_registersLatitudeHeaderSecurityScheme() {
        // given & when
        OpenAPI openAPI = openApiConfig.openAPI();

        // then
        SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get(OpenApiConfig.LATITUDE_HEADER);
        assertThat(scheme).isNotNull();
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.APIKEY);
        assertThat(scheme.getIn()).isEqualTo(SecurityScheme.In.HEADER);
        assertThat(scheme.getName()).isEqualTo("X-Latitude");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 X-Longitude 위치 헤더 스키마가 등록된다.")
    void openAPI_registersLongitudeHeaderSecurityScheme() {
        // given & when
        OpenAPI openAPI = openApiConfig.openAPI();

        // then
        SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get(OpenApiConfig.LONGITUDE_HEADER);
        assertThat(scheme).isNotNull();
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.APIKEY);
        assertThat(scheme.getIn()).isEqualTo(SecurityScheme.In.HEADER);
        assertThat(scheme.getName()).isEqualTo("X-Longitude");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 JWT 인증과 위치 헤더가 전역 보안 요구사항으로 적용된다.")
    void openAPI_appliesGlobalSecurityRequirement() {
        // given & when
        OpenAPI openAPI = openApiConfig.openAPI();

        // then
        assertThat(openAPI.getSecurity()).hasSize(1);
        SecurityRequirement requirement = openAPI.getSecurity().getFirst();
        assertThat(requirement).containsKeys(
                OpenApiConfig.BEARER_AUTH,
                OpenApiConfig.LATITUDE_HEADER,
                OpenApiConfig.LONGITUDE_HEADER
        );
    }

    @Test
    @DisplayName("dev 프로필 설정에서는 Swagger UI와 API Docs가 활성화되고 인증 유지 옵션이 켜져 있다.")
    void devProfile_enablesSwaggerUiAndApiDocs() {
        // given & when
        Properties properties = loadYamlProperties("application-dev.yml");

        // then
        assertThat(properties.getProperty("springdoc.api-docs.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("springdoc.swagger-ui.persist-authorization")).isEqualTo("true");
    }

    @Test
    @DisplayName("prod 프로필 설정에서는 Swagger UI와 API Docs가 비활성화된다.")
    void prodProfile_disablesSwaggerUiAndApiDocs() {
        // given & when
        Properties properties = loadYamlProperties("application-prod.yml");

        // then
        assertThat(properties.getProperty("springdoc.api-docs.enabled")).isEqualTo("false");
        assertThat(properties.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("false");
    }

    private Properties loadYamlProperties(String fileName) {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource(fileName));
        Properties properties = factory.getObject();
        assertThat(properties).isNotNull();
        return properties;
    }
}
