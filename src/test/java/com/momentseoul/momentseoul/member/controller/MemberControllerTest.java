package com.momentseoul.momentseoul.member.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.controller.dto.request.LoginRequest;
import com.momentseoul.momentseoul.auth.controller.dto.request.TokenReissueRequest;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberSignUpRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberWithdrawRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.NicknameChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.PasswordChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.ProfileImageUpdateRequest;
import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ApiTest
@RequiredArgsConstructor
class MemberControllerTest {

    private static final String GANGNAM_LAT = "37.4981";
    private static final String GANGNAM_LNG = "127.0285";
    private static final String OUTSIDE_SEOUL_LAT = "35.1796";
    private static final String OUTSIDE_SEOUL_LNG = "129.0756";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final PasswordEncoder passwordEncoder;
    private final StorageProperties storageProperties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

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

    @Test
    @DisplayName("현재 위치 Zone과 일치하는 등록 동네로 회원가입하면 200 OK와 memberId를 반환하고 DB에 해싱된 비밀번호와 기본 프로필 이미지로 저장된다.")
    void signUp_withMatchingZone_returns200AndSavesMemberInDb() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        LocalDate birthDate = LocalDate.of(1998, 5, 10);
        String body = toJson(new MemberSignUpRequest(
                "newuser@example.com", "모먼트서울", "password1234", birthDate, Gender.MALE, gangnamZoneId
        ));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/members")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").isNumber())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andReturn();

        // then
        long memberId = readJson(result).path("data").path("memberId").asLong();
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                """
                SELECT email, nickname, password, profile_image_url, birth_date, gender, zone_id, status
                FROM member
                WHERE member_id = ?
                """,
                memberId
        );
        assertThat(saved.get("email")).isEqualTo("newuser@example.com");
        assertThat(saved.get("nickname")).isEqualTo("모먼트서울");
        String encodedPassword = (String) saved.get("password");
        assertThat(encodedPassword).isNotEqualTo("password1234");
        assertThat(passwordEncoder.matches("password1234", encodedPassword)).isTrue();
        assertThat(saved.get("profile_image_url")).isEqualTo("/images/default-profile.png");
        assertThat(((Date) saved.get("birth_date")).toLocalDate()).isEqualTo(birthDate);
        assertThat(saved.get("gender")).isEqualTo("MALE");
        assertThat(saved.get("zone_id")).isEqualTo(gangnamZoneId);
        assertThat(saved.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("서울 비거주(zoneId: null)로 위치 헤더 없이 회원가입하면 200 OK를 반환하고 DB에 zone_id가 NULL로 저장된다.")
    void signUp_nonSeoulResidentWithoutLocationHeaders_returns200AndSavesNullZoneId() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "visitor@example.com", "서울방문객", "password1234", LocalDate.of(2000, 1, 1), Gender.FEMALE, null
        ));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").isNumber())
                .andExpect(jsonPath("$.error").doesNotExist())
                .andReturn();

        // then
        long memberId = readJson(result).path("data").path("memberId").asLong();
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT zone_id, status FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(saved.get("zone_id")).isNull();
        assertThat(saved.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("회원가입 요청에 유효하지 않은 Bearer 토큰 헤더가 포함되어도 401로 차단되지 않는다.")
    void signUp_withInvalidBearerToken_allowsRequest() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "public@example.com", "공개유저", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-or-expired-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").isNumber());
    }

    @Test
    @DisplayName("이메일 형식이 올바르지 않으면 회원가입 시 400 상태와 INVALID_EMAIL 에러를 반환한다.")
    void signUp_invalidEmail_returns400InvalidEmail() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "invalid-email", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_EMAIL.getCode()));
    }

    @Test
    @DisplayName("이미 사용 중인 이메일로 회원가입하면 400 상태와 DUPLICATE_EMAIL 에러를 반환한다.")
    void signUp_duplicateEmail_returns400DuplicateEmail() throws Exception {
        // given
        insertMember("taken@example.com", "기존유저");
        String body = toJson(new MemberSignUpRequest(
                "taken@example.com", "새유저", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.DUPLICATE_EMAIL.getCode()));
    }

    @Test
    @DisplayName("닉네임이 규칙에 맞지 않으면 회원가입 시 400 상태와 INVALID_NICKNAME 에러를 반환한다.")
    void signUp_invalidNickname_returns400InvalidNickname() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "공백 닉네임", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_NICKNAME.getCode()));
    }

    @Test
    @DisplayName("이미 사용 중인 닉네임으로 회원가입하면 400 상태와 DUPLICATE_NICKNAME 에러를 반환한다.")
    void signUp_duplicateNickname_returns400DuplicateNickname() throws Exception {
        // given
        insertMember("existing@example.com", "중복닉네임");
        String body = toJson(new MemberSignUpRequest(
                "new@example.com", "중복닉네임", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.DUPLICATE_NICKNAME.getCode()));
    }

    @Test
    @DisplayName("비밀번호가 8자 미만이면 회원가입 시 400 상태와 INVALID_PASSWORD 에러를 반환한다.")
    void signUp_shortPassword_returns400InvalidPassword() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "1234567", LocalDate.of(1998, 5, 10), Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_PASSWORD.getCode()));
    }

    @Test
    @DisplayName("생년월일이 누락되면 회원가입 시 400 상태와 INVALID_MEMBER_INFO 에러를 반환한다.")
    void signUp_missingBirthDate_returns400InvalidMemberInfo() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", null, Gender.MALE, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_MEMBER_INFO.getCode()));
    }

    @Test
    @DisplayName("성별이 누락되면 회원가입 시 400 상태와 INVALID_MEMBER_INFO 에러를 반환한다.")
    void signUp_missingGender_returns400InvalidMemberInfo() throws Exception {
        // given
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), null, null
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_MEMBER_INFO.getCode()));
    }

    @Test
    @DisplayName("등록 동네를 선택했지만 위치 헤더 없이 요청하면 400 상태와 Z_001 에러를 반환한다.")
    void signUp_withZoneIdWithoutLocationHeaders_returns400MissingLocationHeader() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("등록 동네를 선택했지만 위치 헤더가 숫자가 아니면 400 상태와 Z_002 에러를 반환한다.")
    void signUp_withZoneIdAndNonNumericCoordinate_returns400InvalidCoordinate() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .header("X-Latitude", "not-a-number")
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.INVALID_COORDINATE.getCode()));
    }

    @Test
    @DisplayName("등록 동네를 선택했지만 현재 위치가 서울 서비스 지역 밖이면 403 상태와 Z_003 에러를 반환한다.")
    void signUp_withZoneIdAndOutOfServiceArea_returns403OutOfServiceArea() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .header("X-Latitude", OUTSIDE_SEOUL_LAT)
                        .header("X-Longitude", OUTSIDE_SEOUL_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.OUT_OF_SERVICE_AREA.getCode()));
    }

    @Test
    @DisplayName("선택한 등록 동네가 현재 좌표로 판정된 Zone과 다르면 400 상태와 M_010 에러를 반환한다.")
    void signUp_withZoneIdMismatchCurrentZone_returns400InvalidMemberInfo() throws Exception {
        // given
        loadZoneData();
        Long mapoZoneId = findZoneId("마포구");
        String body = toJson(new MemberSignUpRequest(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, mapoZoneId
        ));

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_MEMBER_INFO.getCode()));
    }

    @Test
    @DisplayName("유효하지 않은 성별 값으로 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void signUp_invalidGenderEnum_returns400InvalidRequest() throws Exception {
        // given
        String body = """
                {
                  "email": "user@example.com",
                  "nickname": "모먼트서울",
                  "password": "password1234",
                  "birthDate": "1998-05-10",
                  "gender": "UNKNOWN",
                  "zoneId": null
                }
                """;

        // when & then
        mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 회원가입 API가 Members 태그와 공개 보안 설정, 에러 예시로 문서화된다.")
    void apiDocs_includesSignUpEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.summary").value("회원가입"))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.security").isEmpty())
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_001'].value.error.code").value(MemberError.INVALID_EMAIL.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_002'].value.error.code").value(MemberError.DUPLICATE_EMAIL.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_003'].value.error.code").value(MemberError.INVALID_NICKNAME.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_004'].value.error.code").value(MemberError.DUPLICATE_NICKNAME.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_005'].value.error.code").value(MemberError.INVALID_PASSWORD.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['M_010'].value.error.code").value(MemberError.INVALID_MEMBER_INFO.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['Z_001'].value.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['Z_002'].value.error.code").value(ZoneError.INVALID_COORDINATE.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members'].post.responses['403'].content['application/json'].examples['Z_003'].value.error.code").value(ZoneError.OUT_OF_SERVICE_AREA.getCode()));
    }

    @Test
    @DisplayName("등록 동네가 있는 로그인 회원이 내 정보를 조회하면 200 OK와 기본 정보 및 등록 동네를 반환한다.")
    void getMyProfile_memberWithZone_returns200WithZone() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMember(
                "resident@example.com",
                "강남주민",
                "https://cdn.momentseoul.site/profiles/resident.png",
                LocalDate.of(1996, 3, 15),
                Gender.FEMALE,
                gangnamZoneId,
                "ACTIVE"
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").value(memberId))
                .andExpect(jsonPath("$.data.email").value("resident@example.com"))
                .andExpect(jsonPath("$.data.nickname").value("강남주민"))
                .andExpect(jsonPath("$.data.profileImageUrl").value("https://cdn.momentseoul.site/profiles/resident.png"))
                .andExpect(jsonPath("$.data.birthDate").value("1996-03-15"))
                .andExpect(jsonPath("$.data.gender").value("FEMALE"))
                .andExpect(jsonPath("$.data.zone").value("강남구"))
                .andExpect(jsonPath("$.data.password").doesNotExist())
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("서울 비거주 로그인 회원이 내 정보를 조회하면 200 OK와 zone: null을 반환한다.")
    void getMyProfile_nonSeoulResident_returns200WithNullZone() throws Exception {
        // given
        Long memberId = insertMember(
                "visitor@example.com",
                "서울방문객",
                "/images/default-profile.png",
                LocalDate.of(2000, 1, 1),
                Gender.MALE,
                null,
                "ACTIVE"
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").value(memberId))
                .andExpect(jsonPath("$.data.email").value("visitor@example.com"))
                .andExpect(jsonPath("$.data.nickname").value("서울방문객"))
                .andExpect(jsonPath("$.data.profileImageUrl").value("/images/default-profile.png"))
                .andExpect(jsonPath("$.data.birthDate").value("2000-01-01"))
                .andExpect(jsonPath("$.data.gender").value("MALE"))
                .andExpect(jsonPath("$.data.zone").value(nullValue()))
                .andExpect(jsonPath("$.error").doesNotExist());
    }

    @Test
    @DisplayName("인증 토큰 없이 내 정보를 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getMyProfile_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(get("/api/v1/members/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 내 정보를 조회하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void getMyProfile_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999L);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.NOT_FOUND.getMessage()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰으로 내 정보를 조회하면 400 상태와 INACTIVE_MEMBER 에러를 반환한다.")
    void getMyProfile_inactiveMember_returns400InactiveMember() throws Exception {
        // given
        Long memberId = insertMember(
                "withdrawn@example.com",
                "탈퇴유저",
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "INACTIVE"
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.INACTIVE_MEMBER.getMessage()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 내 정보 조회 API가 Members 태그와 JWT 인증, 에러 예시로 문서화된다.")
    void apiDocs_includesGetMyProfileEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.summary").value("내 정보 조회"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].get.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("로그인한 회원이 유효한 새 닉네임으로 변경 요청하면 200 OK를 반환하고 DB에 변경된 닉네임이 저장된다.")
    void changeNickname_validRequest_returns200AndUpdatesNicknameInDb() throws Exception {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new NicknameChangeRequest("새모먼트서울"));

        // when
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("새모먼트서울");
    }

    @Test
    @DisplayName("로그인한 회원이 본인의 현재 닉네임과 동일한 닉네임으로 변경 요청하면 200 OK를 반환하고 닉네임을 유지한다.")
    void changeNickname_sameAsCurrentNickname_returns200() throws Exception {
        // given
        Long memberId = insertMember("user@example.com", "내닉네임");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new NicknameChangeRequest("내닉네임"));

        // when
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("내닉네임");
    }

    @Test
    @DisplayName("인증 토큰 없이 닉네임 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changeNickname_withoutToken_returns401Unauthorized() throws Exception {
        // given
        String body = toJson(new NicknameChangeRequest("새모먼트서울"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("유효하지 않은 Bearer 토큰으로 닉네임 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changeNickname_withInvalidToken_returns401Unauthorized() throws Exception {
        // given
        String body = toJson(new NicknameChangeRequest("새모먼트서울"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("규칙에 맞지 않는 닉네임으로 변경을 요청하면 400 상태와 INVALID_NICKNAME 에러를 반환하고 DB는 변경되지 않는다.")
    void changeNickname_invalidNickname_returns400InvalidNickname() throws Exception {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new NicknameChangeRequest("공백 포함"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_NICKNAME.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.INVALID_NICKNAME.getMessage()));

        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("기존닉네임");
    }

    @Test
    @DisplayName("다른 회원이 이미 사용 중인 닉네임으로 변경을 요청하면 400 상태와 DUPLICATE_NICKNAME 에러를 반환하고 DB는 변경되지 않는다.")
    void changeNickname_duplicateNickname_returns400DuplicateNickname() throws Exception {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");
        insertMember("other@example.com", "다른유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new NicknameChangeRequest("다른유저"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.DUPLICATE_NICKNAME.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.DUPLICATE_NICKNAME.getMessage()));

        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("내닉네임");
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 닉네임 변경을 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void changeNickname_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999L);
        String body = toJson(new NicknameChangeRequest("새모먼트서울"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰으로 닉네임 변경을 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환한다.")
    void changeNickname_inactiveMember_returns400InactiveMember() throws Exception {
        // given
        Long memberId = insertMember("inactive@example.com", "탈퇴유저");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + memberId, "withdrawn_" + memberId, memberId
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new NicknameChangeRequest("새모먼트서울"));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));
    }

    @Test
    @DisplayName("요청 본문 없이 닉네임 변경을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void changeNickname_missingBody_returns400InvalidRequest() throws Exception {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/nickname")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 닉네임 변경 API가 Members 태그와 전역 JWT 인증, 에러 예시로 문서화된다.")
    void apiDocs_includesChangeNicknameEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.summary").value("닉네임 변경"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['400'].content['application/json'].examples['M_003'].value.error.code").value(MemberError.INVALID_NICKNAME.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['400'].content['application/json'].examples['M_004'].value.error.code").value(MemberError.DUPLICATE_NICKNAME.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/nickname'].patch.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("로그인한 회원이 비밀번호를 변경하면 200 OK를 반환하고 DB 비밀번호 갱신, Refresh Token 삭제, Access Token 블랙리스트 등록이 반영된다.")
    void changePassword_validRequest_returns200AndUpdatesPasswordAndInvalidatesTokens() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        JsonNode tokens = login("user@example.com", "currentPass123");
        String accessToken = tokens.get("accessToken").asString();
        String jti = jwtTokenProvider.decodeAccessToken(accessToken).getId();
        String body = toJson(new PasswordChangeRequest("currentPass123", "newPassword123"));

        // when
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        String savedPassword = jdbcTemplate.queryForObject(
                "SELECT password FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(passwordEncoder.matches("newPassword123", savedPassword)).isTrue();
        assertThat(passwordEncoder.matches("currentPass123", savedPassword)).isFalse();
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isTrue();
    }

    @Test
    @DisplayName("비밀번호를 변경한 뒤 기존 Access Token으로 다시 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changePassword_afterChange_oldAccessTokenIsRejectedWith401() throws Exception {
        // given
        insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = login("user@example.com", "currentPass123").get("accessToken").asString();
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("newPassword123", "anotherPass123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("비밀번호를 변경한 뒤 기존 Refresh Token으로 토큰 재발급을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changePassword_afterChange_oldRefreshTokenIsRejectedWith401() throws Exception {
        // given
        insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        JsonNode tokens = login("user@example.com", "currentPass123");
        String accessToken = tokens.get("accessToken").asString();
        String refreshToken = tokens.get("refreshToken").asString();
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("비밀번호를 변경한 뒤 새 비밀번호로 로그인하면 200 OK와 새 토큰을 발급받는다.")
    void changePassword_afterChange_canLoginWithNewPassword() throws Exception {
        // given
        insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = login("user@example.com", "currentPass123").get("accessToken").asString();
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new LoginRequest("user@example.com", "newPassword123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.refreshToken").isNotEmpty());
    }

    @Test
    @DisplayName("현재 비밀번호가 일치하지 않으면 400 상태와 PASSWORD_MISMATCH 에러를 반환하고 기존 토큰이 유지된다.")
    void changePassword_wrongCurrentPassword_returns400PasswordMismatch() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        JsonNode tokens = login("user@example.com", "currentPass123");
        String accessToken = tokens.get("accessToken").asString();
        String refreshToken = tokens.get("refreshToken").asString();
        String jti = jwtTokenProvider.decodeAccessToken(accessToken).getId();

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("wrongPassword", "newPassword123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.PASSWORD_MISMATCH.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.PASSWORD_MISMATCH.getMessage()));

        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(refreshToken);
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @Test
    @DisplayName("새 비밀번호가 8자 미만이면 400 상태와 INVALID_PASSWORD 에러를 반환한다.")
    void changePassword_shortNewPassword_returns400InvalidPassword() throws Exception {
        // given
        insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = login("user@example.com", "currentPass123").get("accessToken").asString();

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "1234567"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_PASSWORD.getCode()));
    }

    @Test
    @DisplayName("새 비밀번호가 현재 비밀번호와 같으면 400 상태와 SAME_AS_CURRENT_PASSWORD 에러를 반환한다.")
    void changePassword_sameAsCurrentPassword_returns400SameAsCurrentPassword() throws Exception {
        // given
        insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = login("user@example.com", "currentPass123").get("accessToken").asString();

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "currentPass123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.SAME_AS_CURRENT_PASSWORD.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 비밀번호 변경을 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환한다.")
    void changePassword_inactiveMember_returns400InactiveMember() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 비밀번호 변경을 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void changePassword_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999L);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("요청 본문 없이 비밀번호 변경을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void changePassword_missingBody_returns400InvalidRequest() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("Access Token 없이 비밀번호 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changePassword_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Refresh Token을 Bearer 헤더에 담아 비밀번호 변경을 요청하면 401 상태를 반환하고 비밀번호와 Refresh Token은 유지된다.")
    void changePassword_refreshTokenInBearerHeader_returns401Unauthorized() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String refreshToken = login("user@example.com", "currentPass123").get("refreshToken").asString();

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new PasswordChangeRequest("currentPass123", "newPassword123"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));

        String savedPassword = jdbcTemplate.queryForObject(
                "SELECT password FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(passwordEncoder.matches("currentPass123", savedPassword)).isTrue();
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(refreshToken);
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 비밀번호 변경 API가 Members 태그와 에러 예시로 문서화된다.")
    void apiDocs_includesChangePasswordEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.summary").value("비밀번호 변경"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['400'].content['application/json'].examples['M_005'].value.error.code").value(MemberError.INVALID_PASSWORD.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['400'].content['application/json'].examples['M_006'].value.error.code").value(MemberError.SAME_AS_CURRENT_PASSWORD.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['400'].content['application/json'].examples['M_007'].value.error.code").value(MemberError.PASSWORD_MISMATCH.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/password'].patch.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("서비스 이미지 저장소 URL로 프로필 이미지 변경을 요청하면 200 OK와 변경된 URL을 반환하고 DB가 갱신된다.")
    void updateProfileImage_validStorageUrl_returns200AndUpdatesDb() throws Exception {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String newImageUrl = validImageUrl("jpg");
        String body = toJson(new ProfileImageUpdateRequest(newImageUrl));

        // when
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.profileImageUrl").value(newImageUrl))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo(newImageUrl);
    }

    @Test
    @DisplayName("프로필 이미지 변경 요청에 null을 전달하면 200 OK와 기본 이미지 URL을 반환하고 DB가 기본 이미지로 복귀된다.")
    void updateProfileImage_nullUrl_returns200AndResetsToDefaultImageInDb() throws Exception {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        jdbcTemplate.update(
                "UPDATE member SET profile_image_url = ? WHERE member_id = ?",
                validImageUrl("png"), memberId
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new ProfileImageUpdateRequest(null));

        // when
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.profileImageUrl").value("/images/default-profile.png"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("외부 도메인 이미지 URL로 프로필 이미지 변경을 요청하면 400 상태와 INVALID_IMAGE_URL 에러를 반환하고 DB는 변경되지 않는다.")
    void updateProfileImage_externalUrl_returns400InvalidImageUrlWithoutUpdatingDb() throws Exception {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String externalUrl = "https://evil.example.com/" + storageProperties.bucket() + "/" + UUID.randomUUID() + ".jpg";
        String body = toJson(new ProfileImageUpdateRequest(externalUrl));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.INVALID_IMAGE_URL.getCode()))
                .andExpect(jsonPath("$.error.message").value(ImageError.INVALID_IMAGE_URL.getMessage()));

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("공백 문자열로 프로필 이미지 변경을 요청하면 400 상태와 INVALID_IMAGE_URL 에러를 반환한다.")
    void updateProfileImage_blankUrl_returns400InvalidImageUrl() throws Exception {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new ProfileImageUpdateRequest("   "));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.INVALID_IMAGE_URL.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 프로필 이미지 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void updateProfileImage_withoutToken_returns401Unauthorized() throws Exception {
        // given
        String body = toJson(new ProfileImageUpdateRequest(validImageUrl("jpg")));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 프로필 이미지 변경을 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void updateProfileImage_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999L);
        String body = toJson(new ProfileImageUpdateRequest(validImageUrl("jpg")));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 프로필 이미지 변경을 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환하고 DB는 변경되지 않는다.")
    void updateProfileImage_inactiveMember_returns400InactiveMemberWithoutUpdatingDb() throws Exception {
        // given
        Long memberId = insertMember("withdrawn@example.com", "탈퇴유저");
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        String body = toJson(new ProfileImageUpdateRequest(validImageUrl("jpg")));

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("요청 본문 없이 프로필 이미지 변경을 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void updateProfileImage_missingBody_returns400InvalidRequest() throws Exception {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/profile-image")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 프로필 이미지 변경 API가 Members 태그와 에러 예시로 문서화된다.")
    void apiDocs_includesUpdateProfileImageEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.summary").value("프로필 이미지 변경"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['400'].content['application/json'].examples['I_005'].value.error.code").value(ImageError.INVALID_IMAGE_URL.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/profile-image'].patch.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("로그인한 회원이 올바른 비밀번호로 탈퇴하면 200 OK를 반환하고 DB 익명화·좋아요 삭제와 Redis 토큰 무효화가 반영된다.")
    void withdraw_validPassword_returns200AndReflectsDbAndRedis() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithRawPassword("withdraw@example.com", "탈퇴유저", "password1234");
        Long otherMemberId = insertMemberWithRawPassword("other@example.com", "다른유저", "password1234");
        Long ownPostId = insertPost(memberId, gangnamZoneId);
        Long otherPostId = insertPost(otherMemberId, gangnamZoneId);
        insertPostLike(ownPostId, memberId);
        insertPostLike(otherPostId, memberId);
        insertPostLike(ownPostId, otherMemberId);

        JsonNode tokens = login("withdraw@example.com", "password1234");
        String accessToken = tokens.get("accessToken").asString();
        String jti = jwtTokenProvider.decodeAccessToken(accessToken).getId();

        // when
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        Map<String, Object> memberRow = jdbcTemplate.queryForMap(
                "SELECT email, nickname, status, deleted_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(memberRow.get("email")).isEqualTo("withdrawn_" + memberId);
        assertThat(memberRow.get("nickname")).isEqualTo("withdrawn_" + memberId);
        assertThat(memberRow.get("status")).isEqualTo("INACTIVE");
        assertThat(memberRow.get("deleted_at")).isNotNull();

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, memberId
        )).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, otherMemberId
        )).isEqualTo(1L);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM post WHERE post_id = ?", String.class, ownPostId
        )).isEqualTo("ACTIVE");

        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isTrue();
    }

    @Test
    @DisplayName("탈퇴한 회원이 기존 Access Token으로 보호 API를 호출하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void withdraw_reusingAccessTokenAfterWithdrawal_returns401Unauthorized() throws Exception {
        // given
        insertMemberWithRawPassword("withdraw@example.com", "탈퇴유저", "password1234");
        String accessToken = login("withdraw@example.com", "password1234").get("accessToken").asString();
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 기존 Refresh Token으로 토큰 재발급을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void withdraw_reusingRefreshTokenAfterWithdrawal_returns401Unauthorized() throws Exception {
        // given
        insertMemberWithRawPassword("withdraw@example.com", "탈퇴유저", "password1234");
        JsonNode tokens = login("withdraw@example.com", "password1234");
        String accessToken = tokens.get("accessToken").asString();
        String refreshToken = tokens.get("refreshToken").asString();
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/reissue")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new TokenReissueRequest(refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 기존 이메일과 비밀번호로 다시 로그인하면 400 상태와 INVALID_CREDENTIALS 에러를 반환한다.")
    void withdraw_reloginWithOriginalEmailAfterWithdrawal_returns400InvalidCredentials() throws Exception {
        // given
        insertMemberWithRawPassword("withdraw@example.com", "탈퇴유저", "password1234");
        String accessToken = login("withdraw@example.com", "password1234").get("accessToken").asString();
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new LoginRequest("withdraw@example.com", "password1234"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_CREDENTIALS.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원이 익명화된 이메일과 비밀번호로 로그인을 시도해도 400 상태와 INVALID_CREDENTIALS 에러를 반환한다.")
    void withdraw_reloginWithAnonymizedEmailAfterWithdrawal_returns400InvalidCredentials() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("withdraw@example.com", "탈퇴유저", "password1234");
        String accessToken = login("withdraw@example.com", "password1234").get("accessToken").asString();
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new LoginRequest("withdrawn_" + memberId, "password1234"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INVALID_CREDENTIALS.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 기존 이메일과 닉네임으로 다시 회원가입하면 200 OK를 반환하고 새 회원으로 가입된다.")
    void withdraw_rejoinWithOriginalEmailAndNicknameAfterWithdrawal_returns200() throws Exception {
        // given
        Long withdrawnMemberId = insertMemberWithRawPassword("rejoin@example.com", "재가입유저", "password1234");
        String accessToken = login("rejoin@example.com", "password1234").get("accessToken").asString();
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isOk());

        String signUpBody = toJson(new MemberSignUpRequest(
                "rejoin@example.com", "재가입유저", "newPassword1234", LocalDate.of(1999, 8, 20), Gender.FEMALE, null
        ));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signUpBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.memberId").isNumber())
                .andReturn();

        // then
        long newMemberId = readJson(result).path("data").path("memberId").asLong();
        assertThat(newMemberId).isNotEqualTo(withdrawnMemberId);
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT email, nickname, status FROM member WHERE member_id = ?",
                newMemberId
        );
        assertThat(saved.get("email")).isEqualTo("rejoin@example.com");
        assertThat(saved.get("nickname")).isEqualTo("재가입유저");
        assertThat(saved.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("비밀번호가 일치하지 않으면 회원 탈퇴 시 400 상태와 PASSWORD_MISMATCH 에러를 반환하고 회원과 토큰이 유지된다.")
    void withdraw_wrongPassword_returns400PasswordMismatchAndPreservesState() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("keep@example.com", "유지유저", "password1234");
        JsonNode tokens = login("keep@example.com", "password1234");
        String accessToken = tokens.get("accessToken").asString();
        String refreshToken = tokens.get("refreshToken").asString();
        String jti = jwtTokenProvider.decodeAccessToken(accessToken).getId();

        // when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("wrongPassword"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.PASSWORD_MISMATCH.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.PASSWORD_MISMATCH.getMessage()));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM member WHERE member_id = ?", String.class, memberId
        )).isEqualTo("ACTIVE");
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo(refreshToken);
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @Test
    @DisplayName("요청 본문 없이 회원 탈퇴를 요청하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void withdraw_missingBody_returns400InvalidRequest() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("nobody@example.com", "본문없음", "password1234");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("Access Token 없이 회원 탈퇴를 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void withdraw_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("Refresh Token을 Bearer 헤더에 담아 회원 탈퇴를 요청하면 401 상태를 반환하고 회원은 유지된다.")
    void withdraw_withRefreshTokenInBearerHeader_returns401Unauthorized() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("refresh@example.com", "리프레시", "password1234");
        String refreshToken = login("refresh@example.com", "password1234").get("refreshToken").asString();

        // when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + refreshToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM member WHERE member_id = ?", String.class, memberId
        )).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("이미 탈퇴한 회원이 유효한 Access Token으로 다시 탈퇴를 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환한다.")
    void withdraw_alreadyInactiveMember_returns400InactiveMember() throws Exception {
        // given
        Long memberId = insertMemberWithRawPassword("already@example.com", "이미탈퇴", "password1234");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + memberId, "withdrawn_" + memberId, memberId
        );
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 Access Token으로 탈퇴를 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void withdraw_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999999L);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new MemberWithdrawRequest("password1234"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 회원 탈퇴 API가 Members 태그와 에러 예시로 문서화된다.")
    void apiDocs_includesWithdrawEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.summary").value("회원 탈퇴"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['400'].content['application/json'].examples['M_007'].value.error.code").value(MemberError.PASSWORD_MISMATCH.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['400'].content['application/json'].examples['G_002'].value.error.code").value(CommonError.INVALID_REQUEST.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me'].delete.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("다른 동네가 등록된 회원이 현재 위치 헤더로 등록 동네 변경을 요청하면 200 OK를 반환하고 DB에 현재 위치 Zone이 저장된다.")
    void changeZone_differentRegisteredZone_returns200AndUpdatesZoneInDb() throws Exception {
        // given
        loadZoneData();
        Long mapoZoneId = findZoneId("마포구");
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithZone("resident@example.com", "마포주민", mapoZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        assertThat(findMemberZoneId(memberId)).isEqualTo(gangnamZoneId);
    }

    @Test
    @DisplayName("서울 비거주 회원이 현재 위치 헤더로 등록 동네 변경을 요청하면 200 OK를 반환하고 DB에 현재 위치 Zone이 저장된다.")
    void changeZone_nonSeoulResident_returns200AndSavesZoneInDb() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        assertThat(findMemberZoneId(memberId)).isEqualTo(gangnamZoneId);
    }

    @Test
    @DisplayName("이미 등록된 동네와 같은 Zone에서 등록 동네 변경을 요청하면 400 상태와 M_012 에러를 반환하고 DB는 변경되지 않는다.")
    void changeZone_sameAsRegisteredZone_returns400SameAsCurrentZone() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithZone("resident@example.com", "강남주민", gangnamZoneId, "ACTIVE");
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", initialUpdatedAt, memberId);
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.SAME_AS_CURRENT_ZONE.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.SAME_AS_CURRENT_ZONE.getMessage()));

        // then
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT zone_id, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(((Number) saved.get("zone_id")).longValue()).isEqualTo(gangnamZoneId);
        assertThat((LocalDateTime) saved.get("updated_at")).isEqualTo(initialUpdatedAt);
    }

    @Test
    @DisplayName("서울 서비스 지역 밖에서 등록 동네 변경을 요청하면 403 상태와 Z_003 에러를 반환하고 DB는 변경되지 않는다.")
    void changeZone_outOfServiceArea_returns403OutOfServiceArea() throws Exception {
        // given
        loadZoneData();
        Long mapoZoneId = findZoneId("마포구");
        Long memberId = insertMemberWithZone("resident@example.com", "마포주민", mapoZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", OUTSIDE_SEOUL_LAT)
                        .header("X-Longitude", OUTSIDE_SEOUL_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.OUT_OF_SERVICE_AREA.getCode()));

        // then
        assertThat(findMemberZoneId(memberId)).isEqualTo(mapoZoneId);
    }

    @Test
    @DisplayName("위치 헤더 없이 등록 동네 변경을 요청하면 400 상태와 Z_001 에러를 반환한다.")
    void changeZone_withoutLocationHeaders_returns400MissingLocationHeader() throws Exception {
        // given
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("숫자가 아닌 좌표로 등록 동네 변경을 요청하면 400 상태와 Z_002 에러를 반환한다.")
    void changeZone_nonNumericCoordinate_returns400InvalidCoordinate() throws Exception {
        // given
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "not-a-number")
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.INVALID_COORDINATE.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 등록 동네 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void changeZone_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 등록 동네 변경을 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void changeZone_nonExistingMember_returns404NotFound() throws Exception {
        // given
        loadZoneData();
        String accessToken = jwtTokenProvider.issueAccessToken(999L);

        // when & then
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰으로 등록 동네 변경을 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환하고 DB는 변경되지 않는다.")
    void changeZone_inactiveMember_returns400InactiveMember() throws Exception {
        // given
        loadZoneData();
        Long memberId = insertMemberWithZone("withdrawn@example.com", "탈퇴유저", null, "INACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));

        // then
        assertThat(findMemberZoneId(memberId)).isNull();
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 등록 동네 변경 API가 Members 태그와 위치 헤더, 에러 예시로 문서화된다.")
    void apiDocs_includesChangeZoneEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.summary").value("등록 동네 변경"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.parameters[?(@.name == 'X-Latitude')].in").value("header"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.parameters[?(@.name == 'X-Longitude')].in").value("header"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['400'].content['application/json'].examples['M_012'].value.error.code").value(MemberError.SAME_AS_CURRENT_ZONE.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['400'].content['application/json'].examples['Z_001'].value.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['400'].content['application/json'].examples['Z_002'].value.error.code").value(ZoneError.INVALID_COORDINATE.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['403'].content['application/json'].examples['Z_003'].value.error.code").value(ZoneError.OUT_OF_SERVICE_AREA.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['429'].content['application/json'].examples['M_014'].value.error.code").value(MemberError.ZONE_CHANGE_COOLDOWN.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].patch.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("등록 동네 변경 후 30일 이내에 다시 변경을 요청하면 429 상태와 M_014 에러, 변경 가능 일시를 반환하고 DB는 변경되지 않는다.")
    void changeZone_withinCooldown_returns429ZoneChangeCooldown() throws Exception {
        // given
        loadZoneData();
        Long mapoZoneId = findZoneId("마포구");
        Long memberId = insertMemberWithZone("resident@example.com", "마포주민", mapoZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk());

        // when
        MvcResult result = mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.ZONE_CHANGE_COOLDOWN.getCode()))
                .andReturn();

        // then
        String availableAt = readJson(result).path("error").path("data").path("availableAt").asString();
        assertThat(availableAt).endsWith("+09:00");
        String savedAvailableAt = redisTemplate.opsForValue().get("member:zone-change-cooldown:" + memberId);
        assertThat(OffsetDateTime.parse(availableAt)).isEqualTo(OffsetDateTime.parse(savedAvailableAt));
        assertThat(findMemberZoneId(memberId)).isNull();
    }

    @Test
    @DisplayName("등록 동네가 있는 회원이 위치 헤더 없이 서울 비거주 변경을 요청하면 200 OK를 반환하고 DB의 zone_id가 NULL로 저장된다.")
    void clearZone_memberWithZone_returns200AndSetsZoneNullInDb() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithZone("resident@example.com", "강남주민", gangnamZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.error").doesNotExist());

        // then
        assertThat(findMemberZoneId(memberId)).isNull();
    }

    @Test
    @DisplayName("서울 밖 위치 헤더와 함께 서울 비거주 변경을 요청해도 200 OK를 반환하고 DB의 zone_id가 NULL로 저장된다.")
    void clearZone_outsideSeoulHeaders_returns200AndSetsZoneNullInDb() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithZone("resident@example.com", "강남주민", gangnamZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", OUTSIDE_SEOUL_LAT)
                        .header("X-Longitude", OUTSIDE_SEOUL_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        assertThat(findMemberZoneId(memberId)).isNull();
    }

    @Test
    @DisplayName("이미 서울 비거주인 회원이 서울 비거주 변경을 요청하면 400 상태와 M_013 에러를 반환한다.")
    void clearZone_nonSeoulResident_returns400AlreadyNonResident() throws Exception {
        // given
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.ALREADY_NON_RESIDENT.getCode()))
                .andExpect(jsonPath("$.error.message").value(MemberError.ALREADY_NON_RESIDENT.getMessage()));
    }

    @Test
    @DisplayName("등록 동네 변경 후 30일 이내에 서울 비거주 변경을 요청하면 429 상태와 M_014 에러를 반환하고 DB는 변경되지 않는다.")
    void clearZone_withinCooldown_returns429ZoneChangeCooldown() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);
        mockMvc.perform(patch("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk());

        // when
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.ZONE_CHANGE_COOLDOWN.getCode()));

        // then
        assertThat(findMemberZoneId(memberId)).isEqualTo(gangnamZoneId);
    }

    @Test
    @DisplayName("인증 토큰 없이 서울 비거주 변경을 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void clearZone_withoutToken_returns401Unauthorized() throws Exception {
        // given & when & then
        mockMvc.perform(delete("/api/v1/members/me/zone"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 회원의 토큰으로 서울 비거주 변경을 요청하면 404 상태와 NOT_FOUND 에러를 반환한다.")
    void clearZone_nonExistingMember_returns404NotFound() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(999L);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰으로 서울 비거주 변경을 요청하면 400 상태와 INACTIVE_MEMBER 에러를 반환한다.")
    void clearZone_inactiveMember_returns400InactiveMember() throws Exception {
        // given
        loadZoneData();
        Long gangnamZoneId = findZoneId("강남구");
        Long memberId = insertMemberWithZone("withdrawn@example.com", "탈퇴유저", gangnamZoneId, "INACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(delete("/api/v1/members/me/zone")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 서울 비거주 변경 API가 Members 태그와 에러 예시로 문서화된다.")
    void apiDocs_includesClearZoneEndpoint() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.tags[0]").value("Members"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.summary").value("서울 비거주로 변경"))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.security").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['400'].content['application/json'].examples['M_013'].value.error.code").value(MemberError.ALREADY_NON_RESIDENT.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['400'].content['application/json'].examples['M_009'].value.error.code").value(MemberError.INACTIVE_MEMBER.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['404'].content['application/json'].examples['M_008'].value.error.code").value(MemberError.NOT_FOUND.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/members/me/zone'].delete.responses['429'].content['application/json'].examples['M_014'].value.error.code").value(MemberError.ZONE_CHANGE_COOLDOWN.getCode()));
    }

    private Long insertMemberWithZone(String email, String nickname, Long zoneId, String status) {
        return insertMember(
                email,
                nickname,
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                zoneId,
                status
        );
    }

    private Long findMemberZoneId(Long memberId) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM member WHERE member_id = ?", Long.class, memberId);
    }

    private String validImageUrl(String extension) {
        return storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/" + UUID.randomUUID() + "." + extension;
    }

    private String toJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void loadZoneData() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
    }

    private Long findZoneId(String zoneName) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName);
    }

    private JsonNode login(String email, String rawPassword) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(new LoginRequest(email, rawPassword))))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(result).get("data");
    }

    private Long insertMember(String email, String nickname) {
        return insertMember(
                email,
                nickname,
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "ACTIVE"
        );
    }

    private Long insertMemberWithRawPassword(String email, String nickname, String rawPassword) {
        return insertMemberWithEncodedPassword(
                email,
                nickname,
                passwordEncoder.encode(rawPassword),
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "ACTIVE"
        );
    }

    private Long insertMember(
            String email,
            String nickname,
            String profileImageUrl,
            LocalDate birthDate,
            Gender gender,
            Long zoneId,
            String status
    ) {
        return insertMemberWithEncodedPassword(
                email,
                nickname,
                "$2a$10$encodedPassword",
                profileImageUrl,
                birthDate,
                gender,
                zoneId,
                status
        );
    }

    private Long insertMemberWithEncodedPassword(
            String email,
            String nickname,
            String encodedPassword,
            String profileImageUrl,
            LocalDate birthDate,
            Gender gender,
            Long zoneId,
            String status
    ) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, email);
            ps.setString(2, nickname);
            ps.setString(3, encodedPassword);
            ps.setString(4, profileImageUrl);
            ps.setObject(5, birthDate);
            ps.setString(6, gender.name());
            ps.setObject(7, zoneId);
            ps.setString(8, status);
            ps.setObject(9, now);
            ps.setObject(10, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Long insertPost(Long writerId, Long zoneId) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, 'RESIDENT', ?, '게시글 본문', 37.4981, 127.0285, 'ACTIVE', ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, writerId);
            ps.setLong(2, zoneId);
            ps.setObject(3, now);
            ps.setObject(4, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertPostLike(Long postId, Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                postId, memberId, LocalDateTime.now()
        );
    }
}
