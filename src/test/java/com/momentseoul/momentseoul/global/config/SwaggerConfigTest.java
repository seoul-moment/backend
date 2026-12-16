package com.momentseoul.momentseoul.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.Properties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

class SwaggerConfigTest {

    private final SwaggerConfig swaggerConfig = new SwaggerConfig();

    @Test
    @DisplayName("OpenAPI 빈 생성 시 API 제목, 설명, 버전 메타데이터가 설정된다.")
    void openAPI_registersApiInfo() {
        // given & when
        OpenAPI openAPI = swaggerConfig.openAPI();

        // then
        assertThat(openAPI.getInfo()).isNotNull();
        assertThat(openAPI.getInfo().getTitle()).isEqualTo("Moment Seoul API");
        assertThat(openAPI.getInfo().getDescription()).isNotBlank();
        assertThat(openAPI.getInfo().getVersion()).isEqualTo("v1");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 JWT Bearer 인증 보안 스키마만 등록된다.")
    void openAPI_registersOnlyJwtSecurityScheme() {
        // given & when
        OpenAPI openAPI = swaggerConfig.openAPI();

        // then
        assertThat(openAPI.getComponents().getSecuritySchemes()).containsOnlyKeys(SwaggerConfig.JWT_SCHEME_NAME);
        SecurityScheme scheme = openAPI.getComponents().getSecuritySchemes().get(SwaggerConfig.JWT_SCHEME_NAME);
        assertThat(scheme.getType()).isEqualTo(SecurityScheme.Type.HTTP);
        assertThat(scheme.getScheme()).isEqualTo("bearer");
        assertThat(scheme.getBearerFormat()).isEqualTo("JWT");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 JWT 인증만 전역 보안 요구사항으로 적용된다.")
    void openAPI_appliesJwtAsOnlyGlobalSecurityRequirement() {
        // given & when
        OpenAPI openAPI = swaggerConfig.openAPI();

        // then
        assertThat(openAPI.getSecurity()).hasSize(1);
        assertThat(openAPI.getSecurity().getFirst()).containsOnlyKeys(SwaggerConfig.JWT_SCHEME_NAME);
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 로컬 서버와 운영 서버 URL이 등록된다.")
    void openAPI_registersLocalAndProductionServers() {
        // given & when
        OpenAPI openAPI = swaggerConfig.openAPI();

        // then
        assertThat(openAPI.getServers())
                .extracting(Server::getUrl)
                .containsExactly("http://localhost:8080", "https://api.momentseoul.site");
    }

    @Test
    @DisplayName("OpenAPI 빈 생성 시 도메인별 API 태그 그룹이 등록된다.")
    void openAPI_registersDomainTags() {
        // given & when
        OpenAPI openAPI = swaggerConfig.openAPI();

        // then
        assertThat(openAPI.getTags())
                .extracting(Tag::getName)
                .containsExactly("Authentication", "Members", "Locations", "Posts", "Comments", "Likes", "AI", "Images");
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
    @DisplayName("prod 프로필 설정에서도 Swagger UI와 API Docs가 활성화되고 인증 유지 옵션이 켜져 있다.")
    void prodProfile_enablesSwaggerUiAndApiDocs() {
        // given & when
        Properties properties = loadYamlProperties("application-prod.yml");

        // then
        assertThat(properties.getProperty("springdoc.api-docs.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("true");
        assertThat(properties.getProperty("springdoc.swagger-ui.persist-authorization")).isEqualTo("true");
    }

    private Properties loadYamlProperties(String fileName) {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource(fileName));
        Properties properties = factory.getObject();
        assertThat(properties).isNotNull();
        return properties;
    }
}
