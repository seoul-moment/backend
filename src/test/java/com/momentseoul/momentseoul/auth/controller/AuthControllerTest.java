package com.momentseoul.momentseoul.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.controller.dto.request.LoginRequest;
import com.momentseoul.momentseoul.auth.controller.dto.request.TokenReissueRequest;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.ApiTest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ApiTest
@RequiredArgsConstructor
class AuthControllerTest {

    private static final String EMAIL = "user@example.com";
    private static final String RAW_PASSWORD = "password1234";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Test
    @DisplayName("올바른 이메일과 비밀번호로 로그인하면 200 OK와 토큰을 반환하고 Refresh Token을 Redis에 저장한다.")
    void login_validCredentials_returns200WithTokens() throws Exception {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, RAW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andReturn();

        // then
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
        String accessToken = data.get("accessToken").asString();
        String refreshToken = data.get("refreshToken").asString();
        assertThat(jwtTokenProvider.extractMemberId(jwtTokenProvider.decodeAccessToken(accessToken)))
                .isEqualTo(memberId);
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(refreshToken);
    }

    @Test
    @DisplayName("비밀번호가 일치하지 않으면 400 상태와 INVALID_CREDENTIALS 에러를 반환한다.")
    void login_wrongPassword_returns400InvalidCredentials() throws Exception {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, "wrongPassword"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_CREDENTIALS.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.INVALID_CREDENTIALS.getMessage()));
    }

    @Test
    @DisplayName("존재하지 않는 이메일로 로그인하면 400 상태와 INVALID_CREDENTIALS 에러를 반환한다.")
    void login_nonExistingEmail_returns400InvalidCredentials() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("unknown@example.com", RAW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_CREDENTIALS.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 로그인하면 400 상태와 INVALID_CREDENTIALS 에러를 반환한다.")
    void login_inactiveMember_returns400InvalidCredentials() throws Exception {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, RAW_PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_CREDENTIALS.getCode()));
    }

    @Test
    @DisplayName("요청 본문 없이 로그인을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void login_missingBody_returns400InvalidRequest() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("로그인 요청에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void login_withInvalidBearerToken_allowsRequest() throws Exception {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, RAW_PASSWORD))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("유효한 Refresh Token으로 재발급을 요청하면 200 OK와 새 토큰을 반환하고 Redis의 Refresh Token을 교체한다.")
    void reissue_validRefreshToken_returns200WithNewTokens() throws Exception {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        String refreshToken = login(EMAIL, RAW_PASSWORD).get("refreshToken").asString();

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andReturn();

        // then
        JsonNode data = objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
        String newAccessToken = data.get("accessToken").asString();
        String newRefreshToken = data.get("refreshToken").asString();
        assertThat(newRefreshToken).isNotEqualTo(refreshToken);
        assertThat(jwtTokenProvider.extractMemberId(jwtTokenProvider.decodeAccessToken(newAccessToken)))
                .isEqualTo(memberId);
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(newRefreshToken);
    }

    @Test
    @DisplayName("이미 사용된 Refresh Token으로 재발급을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void reissue_alreadyUsedRefreshToken_returns401Unauthorized() throws Exception {
        // given
        insertMember(EMAIL, RAW_PASSWORD);
        String refreshToken = login(EMAIL, RAW_PASSWORD).get("refreshToken").asString();
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("만료된 Access Token 헤더가 함께 전송되어도 재발급 요청은 차단되지 않는다.")
    void reissue_withInvalidBearerToken_allowsRequest() throws Exception {
        // given
        insertMember(EMAIL, RAW_PASSWORD);
        String refreshToken = login(EMAIL, RAW_PASSWORD).get("refreshToken").asString();

        // when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));
    }

    @Test
    @DisplayName("요청 본문 없이 재발급을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void reissue_missingBody_returns400InvalidRequest() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("로그인한 회원이 로그아웃하면 200 OK를 반환하고 Refresh Token 삭제와 Access Token 블랙리스트 등록이 반영된다.")
    void logout_validAccessToken_returns200AndInvalidatesTokens() throws Exception {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        JsonNode tokens = login(EMAIL, RAW_PASSWORD);
        String accessToken = tokens.get("accessToken").asString();
        String jti = jwtTokenProvider.decodeAccessToken(accessToken).getId();

        // when
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isTrue();
    }

    @Test
    @DisplayName("로그아웃한 Access Token으로 다시 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void logout_alreadyLoggedOutAccessToken_returns401Unauthorized() throws Exception {
        // given
        insertMember(EMAIL, RAW_PASSWORD);
        String accessToken = login(EMAIL, RAW_PASSWORD).get("accessToken").asString();
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Access Token 없이 로그아웃을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void logout_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Refresh Token을 Bearer 헤더에 담아 로그아웃을 요청하면 401 상태를 반환하고 Refresh Token은 삭제되지 않는다.")
    void logout_refreshTokenInBearerHeader_returns401() throws Exception {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        String refreshToken = login(EMAIL, RAW_PASSWORD).get("refreshToken").asString();

        // when & then
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(refreshToken);
    }

    private JsonNode login(String email, String rawPassword) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("data");
    }

    private Long insertMember(String email, String rawPassword) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, 'ACTIVE', ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, email);
            ps.setString(2, "모먼트유저");
            ps.setString(3, passwordEncoder.encode(rawPassword));
            ps.setString(4, "/images/default-profile.png");
            ps.setString(5, "1998-05-10");
            ps.setString(6, "MALE");
            ps.setObject(7, now);
            ps.setObject(8, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
