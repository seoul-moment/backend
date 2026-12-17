package com.momentseoul.momentseoul.member.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;

@ApiTest
@RequiredArgsConstructor
class MemberControllerTest {

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("사용 가능한 이메일로 중복 확인을 요청하면 200 OK와 available: true를 반환한다.")
    void checkEmail_availableEmail_returns200WithAvailableTrue() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-email")
                        .param("email", "available@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("이미 사용 중인 이메일로 중복 확인을 요청하면 200 OK와 available: false를 반환한다.")
    void checkEmail_duplicateEmail_returns200WithAvailableFalse() throws Exception {
        // given
        insertMember("taken@example.com", "기존유저");

        // when & then
        mockMvc.perform(get("/api/v1/members/check-email")
                        .param("email", "taken@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("이메일 형식이 올바르지 않으면 400 상태와 INVALID_EMAIL 에러를 반환한다.")
    void checkEmail_invalidEmailFormat_returns400InvalidEmail() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-email")
                        .param("email", "invalid-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_EMAIL.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.INVALID_EMAIL.getMessage()));
    }

    @Test
    @DisplayName("이메일 파라미터 없이 중복 확인을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void checkEmail_missingEmailParam_returns400InvalidRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("이메일 중복 확인 요청에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void checkEmail_withInvalidBearerToken_allowsRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-email")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token")
                        .param("email", "available@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    @DisplayName("비로그인 상태에서 사용 가능한 닉네임으로 중복 확인을 요청하면 200 OK와 available: true를 반환한다.")
    void checkNickname_anonymousAvailableNickname_returns200WithAvailableTrue() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "모먼트서울"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("비로그인 상태에서 이미 사용 중인 닉네임으로 중복 확인을 요청하면 200 OK와 available: false를 반환한다.")
    void checkNickname_anonymousDuplicateNickname_returns200WithAvailableFalse() throws Exception {
        // given
        insertMember("taken@example.com", "모먼트서울");

        // when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "모먼트서울"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(false))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("로그인 상태에서 본인의 현재 닉네임으로 중복 확인을 요청하면 200 OK와 available: true를 반환한다.")
    void checkNickname_loggedInOwnCurrentNickname_returns200WithAvailableTrue() throws Exception {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .param("nickname", "내닉네임"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(true));
    }

    @Test
    @DisplayName("로그인 상태에서 다른 회원이 사용 중인 닉네임으로 중복 확인을 요청하면 200 OK와 available: false를 반환한다.")
    void checkNickname_loggedInOtherMemberNickname_returns200WithAvailableFalse() throws Exception {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");
        insertMember("other@example.com", "다른유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .param("nickname", "다른유저"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(false));
    }

    @Test
    @DisplayName("닉네임이 2자 미만이면 400 상태와 INVALID_NICKNAME 에러를 반환한다.")
    void checkNickname_shorterThan2Chars_returns400InvalidNickname() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "가"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_NICKNAME.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.INVALID_NICKNAME.getMessage()));
    }

    @Test
    @DisplayName("닉네임이 10자를 초과하면 400 상태와 INVALID_NICKNAME 에러를 반환한다.")
    void checkNickname_longerThan10Chars_returns400InvalidNickname() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "열한글자닉네임입니다요"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_NICKNAME.getCode()));
    }

    @Test
    @DisplayName("닉네임에 공백이 포함되면 400 상태와 INVALID_NICKNAME 에러를 반환한다.")
    void checkNickname_containsWhitespace_returns400InvalidNickname() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .param("nickname", "공백 포함"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_NICKNAME.getCode()));
    }

    @Test
    @DisplayName("닉네임 파라미터 없이 중복 확인을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void checkNickname_missingNicknameParam_returns400InvalidRequest() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("닉네임 중복 확인 요청에 유효하지 않은 Bearer 토큰을 함께 보내면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void checkNickname_withInvalidBearerToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/check-nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .param("nickname", "모먼트서울"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 이메일·닉네임 중복 확인 API가 Members 태그와 공개 보안 설정, 에러 예시로 문서화된다.")
    void apiDocs_includesCheckEmailAndCheckNicknameEndpoints() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.summary").value("이메일 중복 확인"))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.responses['400'].content['application/json'].examples['M_001'].value.error.code").value(MemberError.INVALID_EMAIL.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-email'].get.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.summary").value("닉네임 중복 확인"))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.responses['400'].content['application/json'].examples['M_003'].value.error.code").value(MemberError.INVALID_NICKNAME.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/check-nickname'].get.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    private Long insertMember(String email, String nickname) {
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
            ps.setString(2, nickname);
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
}
