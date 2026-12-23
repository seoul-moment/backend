package com.momentseoul.momentseoul.comment.controller;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.comment.controller.dto.request.CommentCreateRequest;
import com.momentseoul.momentseoul.comment.controller.dto.request.CommentUpdateRequest;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ApiTest
@RequiredArgsConstructor
class CommentControllerTest {

    // 강남구 / 마포구 내부 좌표 (zone-data.sql 실제 경계 기준)
    private static final String GANGNAM_LAT = "37.4981";
    private static final String GANGNAM_LNG = "127.0285";
    private static final String MAPO_LAT = "37.5663";
    private static final String MAPO_LNG = "126.9019";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    private Long gangnamZoneId;
    private Long memberId;
    private Long postId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnamZoneId = findZoneId("강남구");
        memberId = insertMember("member1", gangnamZoneId);
        postId = insertPost(memberId, gangnamZoneId, "ACTIVE");
        accessToken = jwtTokenProvider.issueAccessToken(memberId);
    }

    // ===================== GET /api/v1/posts/{postId}/comments =====================

    @Test
    @DisplayName("현재 위치 Zone의 게시글 댓글 목록을 조회하면 200 OK와 원 댓글·대댓글 계층 구조를 작성순으로 반환한다.")
    void getComments_rootsAndReplies_returnsHierarchy() throws Exception {
        // given
        LocalDateTime base = LocalDateTime.now().minusHours(1);
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long firstRootId = insertComment(postId, null, memberId, "ACTIVE", base, base);
        Long secondRootId = insertComment(postId, null, otherMemberId, "ACTIVE", base.plusMinutes(1), base.plusMinutes(1));
        Long replyId = insertComment(postId, firstRootId, otherMemberId, "ACTIVE", base.plusMinutes(2), base.plusMinutes(2));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.comments.length()").value(2))
                .andExpect(jsonPath("$.data.comments[0].commentId").value(firstRootId))
                .andExpect(jsonPath("$.data.comments[0].authorNickname").value("member1"))
                .andExpect(jsonPath("$.data.comments[0].mine").value(true))
                .andExpect(jsonPath("$.data.comments[0].edited").value(false))
                .andExpect(jsonPath("$.data.comments[0].replies.length()").value(1))
                .andExpect(jsonPath("$.data.comments[0].replies[0].commentId").value(replyId))
                .andExpect(jsonPath("$.data.comments[0].replies[0].parentCommentId").value(firstRootId))
                .andExpect(jsonPath("$.data.comments[0].replies[0].authorNickname").value("member2"))
                .andExpect(jsonPath("$.data.comments[0].replies[0].mine").value(false))
                .andExpect(jsonPath("$.data.comments[1].commentId").value(secondRootId))
                .andExpect(jsonPath("$.data.comments[1].replies.length()").value(0));
    }

    @Test
    @DisplayName("원 댓글과 대댓글에 작성 시점의 주민/방문객 구분을 residentType으로 반환한다.")
    void getComments_rootAndReply_returnsResidentType() throws Exception {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");
        jdbcTemplate.update("UPDATE comment SET resident_type = 'VISITOR' WHERE comment_id = ?", replyId);

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].residentType").value("RESIDENT"))
                .andExpect(jsonPath("$.data.comments[0].replies[0].residentType").value("VISITOR"));
    }

    @Test
    @DisplayName("작성 일시를 ISO-8601 KST(+09:00) 형식으로 반환한다.")
    void getComments_createdAt_returnsKstOffset() throws Exception {
        // given
        insertComment(postId, null, "ACTIVE");

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].createdAt").value(endsWith("+09:00")));
    }

    @Test
    @DisplayName("수정된 댓글은 edited가 true로 반환된다.")
    void getComments_editedComment_returnsEditedTrue() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().minusHours(1);
        insertComment(postId, null, memberId, "ACTIVE", createdAt, createdAt.plusMinutes(10));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].edited").value(true));
    }

    @Test
    @DisplayName("탈퇴한 회원의 댓글은 작성자 닉네임이 \"탈퇴한 회원\"으로 표시된다.")
    void getComments_withdrawnAuthor_displaysWithdrawnMember() throws Exception {
        // given
        Long withdrawnMemberId = insertMember("withdrawn_99", gangnamZoneId);
        jdbcTemplate.update("UPDATE member SET status = 'INACTIVE' WHERE member_id = ?", withdrawnMemberId);
        insertComment(postId, null, withdrawnMemberId, "ACTIVE");

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments[0].authorNickname").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.data.comments[0].authorProfileImageUrl").value("/images/default-profile.png"));
    }

    @Test
    @DisplayName("삭제된 댓글은 목록에서 제외된다.")
    void getComments_deletedComment_excludesDeleted() throws Exception {
        // given
        Long activeId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, null, "DELETED");
        insertComment(postId, activeId, "DELETED");

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.comments.length()").value(1))
                .andExpect(jsonPath("$.data.comments[0].commentId").value(activeId))
                .andExpect(jsonPath("$.data.comments[0].replies.length()").value(0));
    }

    @Test
    @DisplayName("댓글이 없는 게시글이면 200 OK와 빈 댓글 목록을 반환한다.")
    void getComments_noComment_returnsEmptyList() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.comments.length()").value(0));
    }

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 403 상태와 ZONE_MISMATCH 에러를 반환한다.")
    void getComments_otherZone_returns403() throws Exception {
        // given
        insertComment(postId, null, "ACTIVE");

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("삭제된 게시글의 댓글 목록을 조회하면 404 상태와 게시글 NOT_FOUND 에러를 반환한다.")
    void getComments_deletedPost_returns404() throws Exception {
        // given
        Long deletedPostId = insertPost(memberId, gangnamZoneId, "DELETED");

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", deletedPostId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 댓글 목록을 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getComments_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 댓글 목록을 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getComments_unauthenticated_returns401() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}/comments", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== POST /api/v1/posts/{postId}/comments =====================

    @Test
    @DisplayName("현재 위치 Zone의 게시글에 원 댓글을 작성하면 200 OK와 생성된 댓글 ID를 반환하고 부모 댓글 없이 저장된다.")
    void createComment_rootComment_returnsCommentId() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest("여기 붕어빵 맛있어요", null));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.commentId").isNumber())
                .andReturn();

        // then
        Long commentId = readCommentId(result);
        Map<String, Object> row = findComment(commentId);
        assertThat(row.get("post_id")).isEqualTo(postId);
        assertThat(row.get("member_id")).isEqualTo(memberId);
        assertThat(row.get("parent_comment_id")).isNull();
        assertThat(row.get("content")).isEqualTo("여기 붕어빵 맛있어요");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("원 댓글 ID를 parentCommentId로 지정하면 200 OK와 함께 대댓글로 저장된다.")
    void createComment_replyToRootComment_savesReply() throws Exception {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentCreateRequest("저도 가봤어요", rootId));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andReturn();

        // then
        assertThat(findComment(readCommentId(result)).get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("대댓글 ID를 parentCommentId로 지정하면 200 OK와 함께 원 댓글의 대댓글로 저장된다.")
    void createComment_replyToReply_savesUnderRootComment() throws Exception {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");
        String body = toJson(new CommentCreateRequest("@member1 맞아요", replyId));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andReturn();

        // then
        assertThat(findComment(readCommentId(result)).get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("다른 게시글의 댓글을 parentCommentId로 지정하면 400 상태와 C_004 에러를 반환한다.")
    void createComment_parentInOtherPost_returns400() throws Exception {
        // given
        Long otherPostId = insertPost(memberId, gangnamZoneId, "ACTIVE");
        Long otherPostCommentId = insertComment(otherPostId, null, "ACTIVE");
        String body = toJson(new CommentCreateRequest("답글", otherPostCommentId));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.INVALID_PARENT_COMMENT.getCode()));
    }

    @Test
    @DisplayName("삭제된 댓글을 parentCommentId로 지정하면 404 상태와 C_002 에러를 반환한다.")
    void createComment_deletedParent_returns404() throws Exception {
        // given
        Long deletedParentId = insertComment(postId, null, "DELETED");
        String body = toJson(new CommentCreateRequest("답글", deletedParentId));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("다른 Zone에서 게시글에 댓글을 작성하면 403 상태와 P_005 에러를 반환한다.")
    void createComment_otherZone_returns403() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest("댓글", null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("삭제된 게시글에 댓글을 작성하면 404 상태와 P_003 에러를 반환한다.")
    void createComment_deletedPost_returns404() throws Exception {
        // given
        Long deletedPostId = insertPost(memberId, gangnamZoneId, "DELETED");
        String body = toJson(new CommentCreateRequest("댓글", null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", deletedPostId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("본문이 500자를 초과하면 400 상태와 C_001 에러를 반환한다.")
    void createComment_contentOver500_returns400() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest("가".repeat(501), null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.INVALID_CONTENT.getCode()));
    }

    @Test
    @DisplayName("본문 없이 댓글을 작성하면 400 상태와 C_001 에러를 반환한다.")
    void createComment_missingContent_returns400() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest(null, null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.INVALID_CONTENT.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 댓글을 작성하면 400 상태와 Z_001 에러를 반환한다.")
    void createComment_missingLocationHeader_returns400() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest("댓글", null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 댓글을 작성하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void createComment_unauthenticated_returns401() throws Exception {
        // given
        String body = toJson(new CommentCreateRequest("댓글", null));

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/comments", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== PATCH /api/v1/comments/{commentId} =====================

    @Test
    @DisplayName("작성자 본인이 댓글을 수정하면 200 OK를 반환하고 DB에 본문과 updated_at이 갱신된다.")
    void updateComment_owner_updatesContent() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        LocalDateTime beforeUpdatedAt = (LocalDateTime) findComment(commentId).get("updated_at");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        Map<String, Object> row = findComment(commentId);
        assertThat(row.get("content")).isEqualTo("수정된 댓글");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat((LocalDateTime) row.get("updated_at")).isAfter(beforeUpdatedAt);
    }

    @Test
    @DisplayName("작성자 본인이 대댓글을 수정하면 200 OK를 반환하고 본문만 바뀌며 부모 댓글 ID는 유지된다.")
    void updateComment_reply_keepsParentCommentId() throws Exception {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("수정된 대댓글"));

        // when
        mockMvc.perform(patch("/api/v1/comments/{commentId}", replyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        Map<String, Object> row = findComment(replyId);
        assertThat(row.get("content")).isEqualTo("수정된 대댓글");
        assertThat(row.get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 수정하면 403 상태와 C_003 에러를 반환하고 본문이 유지된다.")
    void updateComment_notOwner_returns403() throws Exception {
        // given
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long commentId = insertComment(postId, null, otherMemberId, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.NOT_COMMENT_OWNER.getCode()));
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }
    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 403 상태와 P_005 에러를 반환하고 본문이 유지된다.")
    void updateComment_otherZone_returns403() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }
    @Test
    @DisplayName("삭제된 댓글을 수정하면 404 상태와 C_002 에러를 반환하고 본문이 유지된다.")
    void updateComment_deletedComment_returns404() throws Exception {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", deletedCommentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.NOT_FOUND.getCode()));
        assertThat(findComment(deletedCommentId).get("content")).isEqualTo("댓글 본문");
    }
    @Test
    @DisplayName("본문이 500자를 초과하면 400 상태와 C_001 에러를 반환하고 본문이 유지된다.")
    void updateComment_contentOver500_returns400() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("가".repeat(501)));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.INVALID_CONTENT.getCode()));
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }
    @Test
    @DisplayName("본문 없이 댓글을 수정하면 400 상태와 C_001 에러를 반환한다.")
    void updateComment_missingContent_returns400() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentUpdateRequest(null));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.INVALID_CONTENT.getCode()));
    }
    @Test
    @DisplayName("위치 헤더 없이 댓글을 수정하면 400 상태와 Z_001 에러를 반환한다.")
    void updateComment_missingLocationHeader_returns400() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }
    @Test
    @DisplayName("인증 토큰 없이 댓글을 수정하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void updateComment_unauthenticated_returns401() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String body = toJson(new CommentUpdateRequest("수정된 댓글"));

        // when & then
        mockMvc.perform(patch("/api/v1/comments/{commentId}", commentId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }
    // ===================== DELETE /api/v1/comments/{commentId} =====================

    @Test
    @DisplayName("작성자 본인이 원 댓글을 삭제하면 200 OK를 반환하고 원 댓글과 하위 대댓글이 모두 DELETED로 바뀐다.")
    void deleteComment_rootComment_deletesRootAndReplies() throws Exception {
        // given
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long myReplyId = insertComment(postId, rootId, "ACTIVE");
        Long otherReplyId = insertComment(postId, rootId, otherMemberId, "ACTIVE");

        // when
        mockMvc.perform(delete("/api/v1/comments/{commentId}", rootId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        assertThat(findComment(rootId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(myReplyId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(otherReplyId).get("status")).isEqualTo("DELETED");
    }

    @Test
    @DisplayName("작성자 본인이 대댓글을 삭제하면 200 OK를 반환하고 해당 대댓글만 DELETED로 바뀐다.")
    void deleteComment_reply_deletesOnlyReply() throws Exception {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");
        Long otherReplyId = insertComment(postId, rootId, "ACTIVE");

        // when
        mockMvc.perform(delete("/api/v1/comments/{commentId}", replyId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        assertThat(findComment(replyId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(rootId).get("status")).isEqualTo("ACTIVE");
        assertThat(findComment(otherReplyId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 삭제하면 403 상태와 C_003 에러를 반환하고 댓글이 유지된다.")
    void deleteComment_notOwner_returns403() throws Exception {
        // given
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long commentId = insertComment(postId, null, otherMemberId, "ACTIVE");

        // when & then
        mockMvc.perform(delete("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.NOT_COMMENT_OWNER.getCode()));
        assertThat(findComment(commentId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 403 상태와 P_005 에러를 반환하고 댓글이 유지된다.")
    void deleteComment_otherZone_returns403() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        mockMvc.perform(delete("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
        assertThat(findComment(commentId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("이미 삭제된 댓글을 삭제하면 404 상태와 C_002 에러를 반환한다.")
    void deleteComment_deletedComment_returns404() throws Exception {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");

        // when & then
        mockMvc.perform(delete("/api/v1/comments/{commentId}", deletedCommentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommentError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 댓글을 삭제하면 400 상태와 Z_001 에러를 반환한다.")
    void deleteComment_missingLocationHeader_returns400() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        mockMvc.perform(delete("/api/v1/comments/{commentId}", commentId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 댓글을 삭제하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void deleteComment_unauthenticated_returns401() throws Exception {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        mockMvc.perform(delete("/api/v1/comments/{commentId}", commentId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== 테스트 헬퍼 =====================

    private String toJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private Long readCommentId(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("commentId").asLong();
    }

    private Map<String, Object> findComment(Long commentId) {
        return jdbcTemplate.queryForMap(
                "SELECT post_id, member_id, parent_comment_id, content, status, updated_at FROM comment WHERE comment_id = ?",
                commentId);
    }

    private Long findZoneId(String zoneName) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName);
    }

    private Long insertMember(String nickname, Long zoneId) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", zoneId, "ACTIVE", now, now
        );
    }

    private Long insertPost(Long writerId, Long zoneId, String status) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", 37.4981, 127.0285, status, now, now
        );
    }

    private Long insertComment(Long targetPostId, Long parentCommentId, String status) {
        return insertComment(targetPostId, parentCommentId, memberId, status);
    }

    private Long insertComment(Long targetPostId, Long parentCommentId, Long writerId, String status) {
        LocalDateTime now = LocalDateTime.now();
        return insertComment(targetPostId, parentCommentId, writerId, status, now, now);
    }

    private Long insertComment(
            Long targetPostId,
            Long parentCommentId,
            Long writerId,
            String status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'RESIDENT', ?, ?, ?, ?, ?)
                """,
                targetPostId, writerId, parentCommentId, "댓글 본문", status, createdAt, updatedAt
        );
    }

    private Long insertAndReturnKey(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}