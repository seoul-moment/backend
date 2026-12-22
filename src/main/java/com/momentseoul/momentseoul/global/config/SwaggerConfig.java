package com.momentseoul.momentseoul.global.config;

import com.momentseoul.momentseoul.global.swagger.ApiErrorCodeOperationCustomizer;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true", matchIfMissing = true)
public class SwaggerConfig {

    public static final String JWT_SCHEME_NAME = "JWT";
    private static final String BEARER_FORMAT = "JWT";
    private static final String SCHEME = "bearer";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .components(new Components()
                        .addSecuritySchemes(JWT_SCHEME_NAME, createJWTSecurityScheme())
                )
                .addSecurityItem(new SecurityRequirement().addList(JWT_SCHEME_NAME))
                .info(createApiInfo())
                .servers(createServers())
                .tags(createTags());
    }

    @Bean
    public OperationCustomizer apiErrorCodeOperationCustomizer() {
        return new ApiErrorCodeOperationCustomizer();
    }

    /**
     * API 기본 정보 설정
     */
    private Info createApiInfo() {
        return new Info()
                .title("Moment Seoul API")
                .description("현장 GPS 인증 기반 실시간 동네 피드 및 AI 로컬 인사이트 SNS 백엔드 API")
                .version("v1");
    }

    /**
     * JWT 보안 스키마 설정 (전역 적용, 공개 API는 ControllerDoc에서 @SecurityRequirements()로 해제)
     */
    private SecurityScheme createJWTSecurityScheme() {
        return new SecurityScheme()
                .name(JWT_SCHEME_NAME)
                .type(SecurityScheme.Type.HTTP)
                .scheme(SCHEME)
                .bearerFormat(BEARER_FORMAT)
                .description("JWT Access Token을 입력하세요 (Bearer 제외)");
    }

    /**
     * API 서버 정보 설정
     */
    private List<Server> createServers() {
        return List.of(
                new Server()
                        .url("http://localhost:8080")
                        .description("로컬 개발 서버"),
                new Server()
                        .url("https://api.momentseoul.site")
                        .description("운영 서버")
        );
    }

    /**
     * API 태그 그룹 설정
     */
    private List<Tag> createTags() {
        return List.of(
                new Tag()
                        .name("Authentication")
                        .description("🔐 인증 API - 로그인, 로그아웃, 토큰 재발급 API"),
                new Tag()
                        .name("Members")
                        .description("👤 회원 API - 회원가입, 중복 확인, 내 정보 조회·수정, 탈퇴 API"),
                new Tag()
                        .name("Locations")
                        .description("📍 위치 API - 현재 위치(Zone) 조회, 등록 동네 변경 API"),
                new Tag()
                        .name("Posts")
                        .description("📰 게시글 API - 피드 목록, 게시글 조회·작성·수정·삭제 API"),
                new Tag()
                        .name("Comments")
                        .description("💬 댓글 API - 댓글·대댓글 조회, 작성, 수정, 삭제 API"),
                new Tag()
                        .name("Likes")
                        .description("❤️ 좋아요 API - 게시글 좋아요, 좋아요 취소 API"),
                new Tag()
                        .name("AI")
                        .description("🤖 AI API - 동네 브리핑, 추천 Q&A, 인기 장소 API"),
                new Tag()
                        .name("Images")
                        .description("🖼️ 이미지 API - 이미지 업로드 API")
        );
    }
}
