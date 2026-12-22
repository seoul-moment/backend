package com.momentseoul.momentseoul.global.config;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.infrastructure.AccessTokenBlacklistRepository;
import com.momentseoul.momentseoul.auth.jwt.TokenType;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.support.ApiTest;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@ApiTest
@AutoConfigureMetrics
@Import(SecurityConfigTest.TestSecurityController.class)
@RequiredArgsConstructor
class SecurityConfigTest {

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JwtEncoder jwtEncoder;
    private final AccessTokenBlacklistRepository blacklistRepository;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    @Test
    @DisplayName("유효한 Access Token으로 보호 경로에 요청하면 인증에 성공하고 @LoginMemberId에 회원 ID가 주입된다.")
    void protectedEndpoint_validAccessToken_succeedsWithLoginMemberId() throws Exception {
        // given
        Long memberId = insertActiveMember();
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").value(memberId));
    }

    @Test
    @DisplayName("토큰 없이 보호 경로에 요청하면 401 상태와 ApiResponse 공통 에러 형식으로 응답한다.")
    void protectedEndpoint_withoutToken_returns401ApiResponse() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.error.message").value(CommonError.UNAUTHORIZED.getMessage()));
    }

    @Test
    @DisplayName("만료 시각이 10초 지난 Access Token으로 보호 경로에 요청하면 401 상태와 ApiResponse 공통 에러로 응답한다.")
    void protectedEndpoint_expiredAccessToken_returns401ApiResponse() throws Exception {
        // given
        Instant expiredAt = Instant.now().minus(Duration.ofSeconds(10));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("expired-jti")
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(expiredAt.minus(Duration.ofMinutes(30)))
                .expiresAt(expiredAt)
                .build();
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.error.message").value(CommonError.UNAUTHORIZED.getMessage()));
    }

    @Test
    @DisplayName("형식이 잘못된 Bearer 토큰으로 보호 경로에 요청하면 401 상태와 ApiResponse 공통 에러로 응답한다.")
    void protectedEndpoint_malformedToken_returns401ApiResponse() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("권한이 부족한 보호 경로에 유효한 Access Token으로 요청하면 403 상태와 ApiResponse 공통 에러로 응답한다.")
    void protectedEndpoint_insufficientAuthority_returns403ApiResponse() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/admin/only")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.FORBIDDEN.getCode()))
                .andExpect(jsonPath("$.error.message").value(CommonError.FORBIDDEN.getMessage()));
    }

    @Test
    @DisplayName("다른 시크릿으로 서명된 위변조 토큰으로 보호 경로에 요청하면 401 상태와 ApiResponse 에러로 응답한다.")
    void protectedEndpoint_tamperedToken_returns401ApiResponse() throws Exception {
        // given
        SecretKeySpec otherKey = new SecretKeySpec(
                "another-secret-key-for-security-filter-test-32-bytes".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        JwtEncoder otherEncoder = NimbusJwtEncoder.withSecretKey(otherKey).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("tampered-jti")
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plus(Duration.ofMinutes(30)))
                .build();
        String tamperedToken = otherEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tamperedToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Refresh Token을 Authorization 헤더에 담아 보호 경로에 요청하면 401 상태로 거부된다.")
    void protectedEndpoint_refreshTokenInBearerHeader_returns401ApiResponse() throws Exception {
        // given
        String refreshToken = jwtTokenProvider.issueRefreshToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Redis 블랙리스트에 등록된 Access Token으로 보호 경로에 요청하면 401 상태로 거부된다.")
    void protectedEndpoint_blacklistedAccessToken_returns401ApiResponse() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(10L);
        Jwt decoded = jwtTokenProvider.decodeAccessToken(accessToken);
        blacklistRepository.blacklist(decoded.getId(), Duration.ofMinutes(5));

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("회원가입 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_signup_allowsWithoutToken() throws Exception {
        // given
        String body = """
                {
                  "email": "security-signup@example.com",
                  "nickname": "보안테스트",
                  "password": "password1234",
                  "birthDate": "1998-05-10",
                  "gender": "MALE",
                  "zoneId": null
                }
                """;

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("로그인 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_login_allowsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("토큰 재발급 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_reissue_allowsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/reissue"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("토큰 재발급 경로에 만료된 Access Token 헤더가 포함되어도 401로 차단되지 않는다.")
    void publicEndpoint_reissueWithExpiredAccessToken_allowsRequest() throws Exception {
        // given
        Instant expiredAt = Instant.now().minus(Duration.ofMinutes(5));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("reissue-expired-jti")
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(expiredAt.minus(Duration.ofMinutes(30)))
                .expiresAt(expiredAt)
                .build();
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("허용된 Origin의 CORS preflight 요청은 인증 없이 통과하고 허용 헤더를 반환한다.")
    void corsPreflight_allowedOrigin_returnsCorsHeaders() throws Exception {
        // given & when & then
        mockMvc.perform(options("/api/v1/members/me")
                        .header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, X-Latitude, X-Longitude"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    @DisplayName("이메일 중복 확인 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_checkEmail_allowsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-email")
                        .param("email", "user@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("닉네임 중복 확인 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_checkNickname_allowsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("현재 위치 조회 경로는 인증 토큰 없이 호출하면 @LoginMemberId가 null로 전달되어 residentType이 null이다.")
    void publicEndpoint_currentLocationWithoutToken_allowsAnonymous() throws Exception {
        // given
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header("X-Latitude", "37.4981")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.residentType").value(nullValue()));
    }

    @Test
    @DisplayName("현재 위치 조회 경로에 유효한 Access Token을 함께 보내면 @LoginMemberId에 회원 ID가 주입되어 residentType이 판정된다.")
    void publicEndpoint_currentLocationWithValidToken_populatesLoginMemberId() throws Exception {
        // given
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        Long memberId = insertActiveMember();
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.4981")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.residentType").value("VISITOR"));
    }

    @Test
    @DisplayName("Actuator 헬스체크 경로는 인증 토큰 없이 접근할 수 있다.")
    void publicEndpoint_actuatorHealth_allowsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Actuator info 경로는 인증 토큰 없이 접근할 수 있고 빌드 버전 정보를 반환한다.")
    void publicEndpoint_actuatorInfo_returnsBuildVersionWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.name").value("moment-seoul"))
                .andExpect(jsonPath("$.build.version").isNotEmpty());
    }

    @Test
    @DisplayName("Actuator info 경로에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void publicEndpoint_actuatorInfoWithInvalidBearerToken_allowsRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/actuator/info")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.version").isNotEmpty());
    }

    @Test
    @DisplayName("Actuator prometheus 경로는 인증 토큰 없이 접근할 수 있고 Prometheus 포맷 메트릭을 반환한다.")
    void publicEndpoint_actuatorPrometheus_returnsPrometheusMetricsWithoutToken() throws Exception {
        // given & when & then
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(content().string(containsString("# TYPE")))
                .andExpect(content().string(containsString("application=\"moment-seoul\"")));
    }

    @Test
    @DisplayName("Actuator prometheus 경로에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void publicEndpoint_actuatorPrometheusWithInvalidBearerToken_allowsRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/actuator/prometheus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("# TYPE")));
    }

    @Test
    @DisplayName("인증 없이 Actuator prometheus 경로에 GET 외의 HTTP 메서드로 요청하면 401 상태와 ApiResponse 에러로 거부된다.")
    void publicEndpoint_actuatorPrometheusPostWithoutAuthentication_returns401ApiResponse() throws Exception {
        // given & when & then
        mockMvc.perform(post("/actuator/prometheus"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("인증 없이 /swagger-ui.html 요청 시 차단되지 않고 Swagger UI로 리다이렉트된다.")
    void swaggerUiHtml_withoutAuthentication_redirectsToSwaggerUi() throws Exception {
        // given & when & then
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
    }

    @Test
    @DisplayName("인증 없이 /swagger-ui/index.html 요청 시 200 OK를 반환한다.")
    void swaggerUiIndex_withoutAuthentication_returnsOk() throws Exception {
        // given & when & then
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("인증 없이 /v3/api-docs 요청 시 JWT 인증 스키마와 서버 정보가 포함된 OpenAPI 명세를 반환한다.")
    void apiDocs_withoutAuthentication_returnsOpenApiSpecWithJwtSecurityScheme() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Moment Seoul API"))
                .andExpect(jsonPath("$.info.version").value("v1"))
                .andExpect(jsonPath("$.components.securitySchemes.JWT.type").value("http"))
                .andExpect(jsonPath("$.components.securitySchemes.JWT.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.securitySchemes.JWT.bearerFormat").value("JWT"))
                .andExpect(jsonPath("$.components.securitySchemes.latitudeHeader").doesNotExist())
                .andExpect(jsonPath("$.components.securitySchemes.longitudeHeader").doesNotExist())
                .andExpect(jsonPath("$.security[0].JWT").isArray())
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost:8080"))
                .andExpect(jsonPath("$.servers[1].url").value("https://api.momentseoul.site"));
    }

    @Test
    @DisplayName("Swagger API Docs 경로에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void apiDocs_withInvalidBearerToken_allowsRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Moment Seoul API"));
    }

    @Test
    @DisplayName("인증 없이 /v3/api-docs/swagger-config 요청 시 200 OK와 인증 유지 옵션을 반환한다.")
    void swaggerConfig_withoutAuthentication_returnsOkWithPersistAuthorization() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.persistAuthorization").value(true));
    }

    @Test
    @DisplayName("인증 없이 /v3/api-docs.yaml 요청 시 200 OK를 반환한다.")
    void apiDocsYaml_withoutAuthentication_returnsOk() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs.yaml"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("인증 없이 Swagger 경로에 GET 외의 HTTP 메서드로 요청하면 401 상태와 ApiResponse 에러로 거부된다.")
    void apiDocs_postWithoutAuthentication_returns401ApiResponse() throws Exception {
        // given & when & then
        mockMvc.perform(post("/v3/api-docs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    private Long insertActiveMember() {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, 'ACTIVE', ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, "security-me@example.com");
            ps.setString(2, "보안조회");
            ps.setString(3, "$2a$10$encodedPassword");
            ps.setString(4, "/images/default-profile.png");
            ps.setString(5, "1998-05-10");
            ps.setString(6, "MALE");
            ps.setObject(7, now);
            ps.setObject(8, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    @RestController
    static class TestSecurityController {

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/api/v1/admin/only")
        ApiResponse<Void> adminOnly() {
            return ApiResponse.success();
        }

        @PostMapping("/api/v1/auth/login")
        ApiResponse<Void> login() {
            return ApiResponse.success();
        }

        @PostMapping("/api/v1/auth/reissue")
        ApiResponse<Void> reissue() {
            return ApiResponse.success();
        }
    }
}
