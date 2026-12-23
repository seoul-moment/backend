package com.momentseoul.momentseoul;

import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.auth.service.AuthService;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentListResponse;
import com.momentseoul.momentseoul.comment.service.CommentService;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostDetailResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedItemResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedResponse;
import com.momentseoul.momentseoul.post.domain.PostSort;
import com.momentseoul.momentseoul.post.service.PostService;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptStatementFailedException;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ServiceTest
@RequiredArgsConstructor
class MockDataScriptTest {

    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);
    private static final String RAW_PASSWORD = "mock-password-1234";
    private static final List<String> LOAD_SCRIPTS = List.of(
            "00-cleanup.sql", "01-member.sql", "02-post-place.sql", "02-post-template.sql", "02-post.sql",
            "03-comment.sql", "04-post-like.sql");
    private static final String VERIFY_SCRIPT = "05-verify.sql";

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final PostService postService;
    private final CommentService commentService;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
    }

    @Test
    @DisplayName("Mock 데이터를 적재하면 규칙 검증을 통과하고 25개 자치구 모두에 게시글이 저장된다.")
    void loadMockData_passesVerificationAndSavesPostsInAllZones() throws SQLException {
        // when
        loadMockData();

        // then
        Map<String, Integer> postCounts = countActivePostsByZone();
        assertThat(postCounts).hasSize(25)
                .containsEntry("강남구", 154)
                .containsEntry("성동구", 154);
        assertThat(postCounts)
                .allSatisfy((zoneName, count) -> assertThat(count).isGreaterThanOrEqualTo(40));
    }

    @Test
    @DisplayName("실제 장소는 해당 자치구의 게시글에서 서로 다른 회원 3명 이상이 언급한다.")
    void loadMockData_mentionsRealPlacesByDifferentMembers() throws SQLException {
        // given
        Map<String, String> zoneNamesByPlace = Map.of(
                "서울숲", "성동구",
                "무신사", "성동구",
                "베통", "성동구",
                "잠원한강공원", "서초구",
                "스타벅스 선릉역점", "강남구");

        // when
        loadMockData();

        // then
        assertThat(zoneNamesByPlace).allSatisfy((placeName, zoneName) ->
                assertThat(countMembersMentioning(placeName, zoneName)).isGreaterThanOrEqualTo(3));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-31T00:30:00", "2026-12-31T04:00:00", "2026-12-31T19:45:00"})
    @DisplayName("시연 기준 일시가 하루 중 언제여도 규칙 검증을 통과한다.")
    void loadMockData_atAnyTimeOfDay_passesVerification(LocalDateTime mockNow) throws SQLException {
        // when
        loadMockData(mockNow);

        // then
        assertThat(countActivePostsByZone()).hasSize(25);
    }

    @Test
    @DisplayName("Mock 데이터를 다시 적재하면 기존 Mock 데이터를 교체해 건수가 늘어나지 않는다.")
    void loadMockData_twice_replacesPreviousData() throws SQLException {
        // given
        loadMockData();
        List<Integer> firstCounts = countAllTables();

        // when
        loadMockData();

        // then
        assertThat(countAllTables()).isEqualTo(firstCounts);
    }

    @Test
    @DisplayName("Mock 데이터를 다시 적재해도 일반 회원과 일반 회원의 게시글은 유지된다.")
    void loadMockData_keepsRegularMemberData() throws SQLException {
        // given
        Long memberId = insertRegularMember();
        jdbcTemplate.update("""
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, 'VISITOR', ?, '일반 회원의 글', 37.4981, 127.0285, 'ACTIVE', ?, ?)
                """, memberId, findZoneId("강남구"), NOW, NOW);
        loadMockData();

        // when
        loadMockData();

        // then
        Integer postCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post WHERE member_id = ?", Integer.class, memberId);
        assertThat(postCount).isEqualTo(1);
    }

    @Test
    @DisplayName("시연 중 일반 회원이 Mock 게시글에 댓글과 좋아요를 남겨도 다시 적재할 수 있다.")
    void loadMockData_withRegularMemberReactions_reloadsSuccessfully() throws SQLException {
        // given
        loadMockData();
        Long memberId = insertRegularMember();
        Long rootCommentId = findRootCommentIdWithReply();
        Long postId = jdbcTemplate.queryForObject(
                "SELECT post_id FROM comment WHERE comment_id = ?", Long.class, rootCommentId);
        jdbcTemplate.update("""
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'VISITOR', ?, '일반 회원의 대댓글', 'ACTIVE', ?, ?)
                """, postId, memberId, rootCommentId, NOW, NOW);
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)", postId, memberId, NOW);

        // when
        loadMockData();

        // then
        Integer remainingComments = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM comment WHERE member_id = ?", Integer.class, memberId);
        Integer remainingLikes = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Integer.class, memberId);
        assertThat(remainingComments).isZero();
        assertThat(remainingLikes).isZero();
    }

    @Test
    @DisplayName("도메인 규칙을 위반한 데이터가 있으면 검증 스크립트가 실패한다.")
    void verifyMockData_withViolation_throwsException() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            // given
            prepareSession(connection, NOW);
            LOAD_SCRIPTS.forEach(script -> executeScript(connection, script));
            jdbcTemplate.update("UPDATE post SET latitude = 37.3947, longitude = 127.1112 ORDER BY post_id LIMIT 1");

            // when & then
            assertThatThrownBy(() -> executeScript(connection, VERIFY_SCRIPT))
                    .isInstanceOf(ScriptStatementFailedException.class)
                    .hasStackTraceContaining("ck_mock_data_rule_violated");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "demo-gangnam@mock.momentseoul.test",
            "demo-seongdong@mock.momentseoul.test",
            "demo-visitor@mock.momentseoul.test"
    })
    @DisplayName("Mock 데이터를 적재하면 시연 계정으로 로그인할 수 있다.")
    void login_demoAccount_returnsTokens(String email) throws SQLException {
        // given
        loadMockData();

        // when
        LoginResponse response = authService.login(email, RAW_PASSWORD);

        // then
        assertThat(response.accessToken()).isNotBlank();
        assertThat(response.refreshToken()).isNotBlank();
    }

    @ParameterizedTest
    @CsvSource({
            "demo-gangnam@mock.momentseoul.test, 강남구", "demo-gangnam@mock.momentseoul.test, 성동구",
            "demo-seongdong@mock.momentseoul.test, 강남구", "demo-seongdong@mock.momentseoul.test, 성동구",
            "demo-visitor@mock.momentseoul.test, 강남구", "demo-visitor@mock.momentseoul.test, 성동구"
    })
    @DisplayName("시연 계정은 시연 구역에서 내가 쓴 글을 볼 수 있고, 24시간 제한 없이 바로 게시글을 작성할 수 있다.")
    void demoAccount_inDemoZone_hasOwnPostsAndCanWrite(String email, String zoneName) throws SQLException {
        // given
        loadMockData();
        Long memberId = findMemberId(email);
        Long zoneId = findZoneId(zoneName);

        // when
        PostFeedResponse myPosts = postService.getMyPosts(memberId, zoneId, null, 20);
        PostAvailabilityResponse availability = postService.checkAvailability(memberId, zoneId);

        // then
        assertThat(myPosts.posts()).isNotEmpty()
                .allMatch(post -> post.commentCount() > 0 && post.likeCount() > 0);
        assertThat(availability.available()).isTrue();
    }

    @Test
    @DisplayName("Mock 데이터 적재 후 수정된 게시글과 댓글을 조회하면 수정 여부가 true로 반환된다.")
    void getEditedPostAndComment_afterLoad_returnsEdited() throws SQLException {
        // given
        loadMockData();
        Long editedPostId = jdbcTemplate.queryForObject(
                "SELECT MIN(post_id) FROM post WHERE updated_at > created_at", Long.class);
        Long editedCommentId = jdbcTemplate.queryForObject(
                "SELECT MIN(comment_id) FROM comment WHERE updated_at > created_at AND parent_comment_id IS NULL",
                Long.class);
        Long commentedPostId = jdbcTemplate.queryForObject(
                "SELECT post_id FROM comment WHERE comment_id = ?", Long.class, editedCommentId);

        // when
        PostDetailResponse post = postService.getPost(
                findDemoMemberId(), findZoneIdOfPost(editedPostId), "강남구", editedPostId);
        CommentListResponse comments = commentService.getComments(
                findDemoMemberId(), findZoneIdOfPost(commentedPostId), commentedPostId);

        // then
        assertThat(post.edited()).isTrue();
        assertThat(comments.comments())
                .filteredOn(comment -> comment.commentId().equals(editedCommentId))
                .singleElement()
                .satisfies(comment -> assertThat(comment.edited()).isTrue());
    }

    @ParameterizedTest
    @ValueSource(strings = {"강남구", "성동구"})
    @DisplayName("Mock 데이터 적재 후 피드를 조회하면 좋아요·댓글 수가 포함된 게시글이 최신순으로 반환된다.")
    void getFeed_afterLoad_returnsLatestPostsWithReactions(String zoneName) throws SQLException {
        // given
        loadMockData();

        // when
        PostFeedResponse response = postService.getFeed(findDemoMemberId(), findZoneId(zoneName), null, PostSort.LATEST, null, 50);

        // then
        assertThat(response.posts()).hasSize(50);
        assertThat(response.hasNext()).isTrue();
        assertThat(response.posts())
                .extracting(post -> post.createdAt().toInstant())
                .isSortedAccordingTo((a, b) -> b.compareTo(a));
        assertThat(response.posts()).extracting(PostFeedItemResponse::likeCount).anyMatch(count -> count > 0);
        assertThat(response.posts()).extracting(PostFeedItemResponse::commentCount).anyMatch(count -> count > 0);
    }

    @Test
    @DisplayName("Mock 데이터 적재 후 댓글을 조회하면 대댓글이 원 댓글 아래에 묶여 반환된다.")
    void getComments_afterLoad_returnsRepliesUnderRootComment() throws SQLException {
        // given
        loadMockData();
        Long rootCommentId = findRootCommentIdWithReply();
        Long postId = jdbcTemplate.queryForObject(
                "SELECT post_id FROM comment WHERE comment_id = ?", Long.class, rootCommentId);
        Long zoneId = findZoneIdOfPost(postId);

        // when
        CommentListResponse response = commentService.getComments(findDemoMemberId(), zoneId, postId);

        // then
        assertThat(response.comments())
                .filteredOn(comment -> comment.commentId().equals(rootCommentId))
                .singleElement()
                .satisfies(comment -> assertThat(comment.replies())
                        .isNotEmpty()
                        .allMatch(reply -> reply.parentCommentId().equals(rootCommentId)));
    }

    @Test
    @DisplayName("Mock 데이터를 적재하면 모든 자치구에서 원 댓글의 절반 이상을 주민이 작성한다.")
    void loadMockData_residentsWriteAtLeastHalfOfRootCommentsInAllZones() throws SQLException {
        // when
        loadMockData();

        // then
        List<Double> residentRatios = jdbcTemplate.queryForList("""
                SELECT AVG(c.resident_type = 'RESIDENT')
                FROM comment c
                JOIN post p ON p.post_id = c.post_id
                WHERE c.parent_comment_id IS NULL
                GROUP BY p.zone_id
                """, Double.class);
        assertThat(residentRatios).hasSize(25).allMatch(ratio -> ratio >= 0.5 && ratio < 0.8);
    }

    private void loadMockData() throws SQLException {
        loadMockData(NOW);
    }

    /** build-sql.sh와 같은 순서로 하나의 커넥션·트랜잭션에서 스크립트를 실행한다. */
    private void loadMockData(LocalDateTime mockNow) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            prepareSession(connection, mockNow);
            connection.setAutoCommit(false);
            try {
                LOAD_SCRIPTS.forEach(script -> executeScript(connection, script));
                executeScript(connection, VERIFY_SCRIPT);
                connection.commit();
            } catch (RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private void prepareSession(Connection connection, LocalDateTime mockNow) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SET @mock_password_hash = ?, @mock_now = ?")) {
            statement.setString(1, passwordEncoder.encode(RAW_PASSWORD));
            statement.setObject(2, mockNow);
            statement.execute();
        }
    }

    private void executeScript(Connection connection, String fileName) {
        ScriptUtils.executeSqlScript(connection, new EncodedResource(
                new FileSystemResource("scripts/mock-data/" + fileName), StandardCharsets.UTF_8));
    }

    private Map<String, Integer> countActivePostsByZone() {
        return jdbcTemplate.query("""
                SELECT z.zone_name, COUNT(*) AS post_count
                FROM post p
                JOIN zone z ON z.zone_id = p.zone_id
                WHERE p.status = 'ACTIVE'
                GROUP BY z.zone_name
                """, (rs, rowNum) -> Map.entry(rs.getString("zone_name"), rs.getInt("post_count")))
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private Integer countMembersMentioning(String placeName, String zoneName) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT member_id) FROM post WHERE zone_id = ? AND content LIKE CONCAT('%', ?, '%')",
                Integer.class, findZoneId(zoneName), placeName);
    }

    private Long insertRegularMember() {
        jdbcTemplate.update("""
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES ('user@example.com', '일반회원', 'encoded', '/images/default-profile.png', '1998-05-10',
                        'MALE', NULL, 'ACTIVE', ?, ?)
                """, NOW, NOW);
        return findMemberId("user@example.com");
    }

    private Long findDemoMemberId() {
        return findMemberId("demo-visitor@mock.momentseoul.test");
    }

    private Long findMemberId(String email) {
        return jdbcTemplate.queryForObject("SELECT member_id FROM member WHERE email = ?", Long.class, email);
    }

    private Long findZoneId(String zoneName) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName);
    }

    private Long findZoneIdOfPost(Long postId) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM post WHERE post_id = ?", Long.class, postId);
    }

    private Long findRootCommentIdWithReply() {
        return jdbcTemplate.queryForObject(
                "SELECT MIN(parent_comment_id) FROM comment WHERE parent_comment_id IS NOT NULL", Long.class);
    }

    private List<Integer> countAllTables() {
        return Stream.of("member", "post", "comment", "post_like")
                .map(table -> jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class))
                .toList();
    }
}
