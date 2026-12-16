package com.momentseoul.momentseoul;

import com.momentseoul.momentseoul.support.RepositoryTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@RepositoryTest
@RequiredArgsConstructor
class SchemaInitializationTest {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("스키마 초기화가 완료되면 6개 도메인 테이블이 모두 생성된다.")
    void initSchema_createsAllDomainTables() {
        // given
        String query = "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE()";

        // when
        List<String> tableNames = jdbcTemplate.queryForList(query, String.class);

        // then
        assertThat(tableNames).containsExactlyInAnyOrder(
                "zone", "member", "post", "post_image", "comment", "post_like"
        );
    }

    @Test
    @DisplayName("스키마 초기화가 완료되면 도메인 명세의 FK 관계가 모두 정의된다.")
    void initSchema_definesForeignKeysPerDomainSpec() {
        // given
        String query = """
                SELECT constraint_name, table_name, referenced_table_name
                FROM information_schema.referential_constraints
                WHERE constraint_schema = DATABASE()
                """;

        // when
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(query);

        // then
        assertThat(rows)
                .extracting(
                        row -> row.get("CONSTRAINT_NAME"),
                        row -> row.get("TABLE_NAME"),
                        row -> row.get("REFERENCED_TABLE_NAME")
                )
                .containsExactlyInAnyOrder(
                        tuple("fk_member_zone", "member", "zone"),
                        tuple("fk_post_member", "post", "member"),
                        tuple("fk_post_zone", "post", "zone"),
                        tuple("fk_post_image_post", "post_image", "post"),
                        tuple("fk_comment_post", "comment", "post"),
                        tuple("fk_comment_member", "comment", "member"),
                        tuple("fk_comment_parent", "comment", "comment"),
                        tuple("fk_post_like_post", "post_like", "post"),
                        tuple("fk_post_like_member", "post_like", "member")
                );
    }

    @Test
    @DisplayName("스키마 초기화가 완료되면 도메인 명세의 Unique 제약이 모두 정의된다.")
    void initSchema_definesUniqueConstraintsPerDomainSpec() {
        // given
        String query = """
                SELECT table_name, index_name,
                       GROUP_CONCAT(column_name ORDER BY seq_in_index) AS column_names
                FROM information_schema.statistics
                WHERE table_schema = DATABASE()
                  AND non_unique = 0
                  AND index_name <> 'PRIMARY'
                GROUP BY table_name, index_name
                """;

        // when
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(query);

        // then
        assertThat(rows)
                .extracting(
                        row -> row.get("TABLE_NAME"),
                        row -> row.get("INDEX_NAME"),
                        row -> row.get("column_names")
                )
                .containsExactlyInAnyOrder(
                        tuple("zone", "zone_name", "zone_name"),
                        tuple("member", "uk_member_email", "email"),
                        tuple("member", "uk_member_nickname", "nickname"),
                        tuple("post_like", "uk_post_like_post_member", "post_id,member_id")
                );
    }

    @Test
    @DisplayName("스키마 초기화가 완료되면 zone.boundary는 SRID 4326 컬럼이며 공간 인덱스를 가진다.")
    void initSchema_zoneBoundaryHasSrid4326AndSpatialIndex() {
        // given
        String sridQuery = """
                SELECT srs_id FROM information_schema.st_geometry_columns
                WHERE table_schema = DATABASE() AND table_name = 'zone' AND column_name = 'boundary'
                """;
        String indexQuery = """
                SELECT index_type FROM information_schema.statistics
                WHERE table_schema = DATABASE() AND table_name = 'zone' AND index_name = 'idx_zone_boundary'
                """;

        // when
        Integer srid = jdbcTemplate.queryForObject(sridQuery, Integer.class);
        String indexType = jdbcTemplate.queryForObject(indexQuery, String.class);

        // then
        assertThat(srid).isEqualTo(4326);
        assertThat(indexType).isEqualTo("SPATIAL");
    }

    @Test
    @DisplayName("이미 테이블이 존재하는 상태에서 스키마 스크립트를 다시 실행해도 오류 없이 완료된다.")
    void executeSchemaScripts_tablesAlreadyExist_completesWithoutError() {
        // given
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ClassPathResource("sql/zone-schema.sql"),
                new ClassPathResource("sql/member-schema.sql"),
                new ClassPathResource("sql/post-schema.sql"),
                new ClassPathResource("sql/comment-schema.sql"),
                new ClassPathResource("sql/post-like-schema.sql")
        );

        // when & then
        assertThatCode(() -> populator.execute(dataSource)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("이미 존재하는 이메일로 회원을 저장하면 이메일 Unique 제약 위반 예외가 발생한다.")
    void insertMember_duplicateEmail_throwsDuplicateKeyException() {
        // given
        insertMember("user@test.com", "first", null);

        // when & then
        assertThatThrownBy(() -> insertMember("user@test.com", "second", null))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_member_email");
    }

    @Test
    @DisplayName("이미 존재하는 닉네임으로 회원을 저장하면 닉네임 Unique 제약 위반 예외가 발생한다.")
    void insertMember_duplicateNickname_throwsDuplicateKeyException() {
        // given
        insertMember("first@test.com", "nickname", null);

        // when & then
        assertThatThrownBy(() -> insertMember("second@test.com", "nickname", null))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_member_nickname");
    }

    @Test
    @DisplayName("등록 동네가 없는(서울 비거주) 회원은 zone_id가 NULL로 저장된다.")
    void insertMember_withoutZone_savesNullZoneId() {
        // given
        Long memberId = insertMember("user@test.com", "nickname", null);

        // when
        Long zoneId = jdbcTemplate.queryForObject(
                "SELECT zone_id FROM member WHERE member_id = ?", Long.class, memberId
        );

        // then
        assertThat(zoneId).isNull();
    }

    @Test
    @DisplayName("탈퇴 처리된 withdrawn_{member_id} 형식의 닉네임은 10자를 넘어도 저장된다.")
    void updateMember_withdrawnNickname_savesNickname() {
        // given
        Long memberId = insertMember("user@test.com", "nickname", null);
        String withdrawnNickname = "withdrawn_" + Long.MAX_VALUE;

        // when
        jdbcTemplate.update("UPDATE member SET nickname = ? WHERE member_id = ?", withdrawnNickname, memberId);

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?", String.class, memberId
        );
        assertThat(savedNickname).isEqualTo(withdrawnNickname);
    }

    @Test
    @DisplayName("같은 회원이 같은 게시글에 좋아요를 중복 저장하면 Unique 제약 위반 예외가 발생한다.")
    void insertPostLike_duplicatePostAndMember_throwsDuplicateKeyException() {
        // given
        Long zoneId = insertZone("강남구");
        Long memberId = insertMember("user@test.com", "nickname", zoneId);
        Long postId = insertPost(memberId, zoneId);
        insertPostLike(postId, memberId);

        // when & then
        assertThatThrownBy(() -> insertPostLike(postId, memberId))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_post_like_post_member");
    }

    @Test
    @DisplayName("존재하지 않는 게시글에 좋아요를 저장하면 FK 제약 위반 예외가 발생한다.")
    void insertPostLike_nonExistentPost_throwsDataIntegrityViolationException() {
        // given
        Long memberId = insertMember("user@test.com", "nickname", null);
        Long nonExistentPostId = 999L;

        // when & then
        assertThatThrownBy(() -> insertPostLike(nonExistentPostId, memberId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_post_like_post");
    }

    private Long insertZone(String zoneName) {
        return insertAndReturnId(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText("
                        + "'MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))', "
                        + "4326, 'axis-order=long-lat'))",
                zoneName
        );
    }

    private Long insertMember(String email, String nickname, Long zoneId) {
        return insertAndReturnId(
                "INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender, zone_id, "
                        + "status, created_at, updated_at) "
                        + "VALUES (?, ?, 'encoded-password', 'default.png', '2000-01-01', 'MALE', ?, 'ACTIVE', "
                        + "NOW(6), NOW(6))",
                email, nickname, zoneId
        );
    }

    private Long insertPost(Long memberId, Long zoneId) {
        return insertAndReturnId(
                "INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude, status, "
                        + "created_at, updated_at) "
                        + "VALUES (?, 'RESIDENT', ?, '본문', 37.4979, 127.0276, 'ACTIVE', NOW(6), NOW(6))",
                memberId, zoneId
        );
    }

    private void insertPostLike(Long postId, Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, NOW(6))",
                postId, memberId
        );
    }

    private Long insertAndReturnId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}