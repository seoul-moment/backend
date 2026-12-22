package com.momentseoul.momentseoul.member.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.MemberStatus;
import com.momentseoul.momentseoul.support.RepositoryTest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.util.ReflectionTestUtils;

@RepositoryTest
@RequiredArgsConstructor
class MemberMapperTest {

    private final MemberMapper memberMapper;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("DB에 동일한 이메일이 존재하면 existsByEmail이 true를 반환한다.")
    void existsByEmail_existingEmail_returnsTrue() {
        // given
        insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("DB에 동일한 이메일이 존재하지 않으면 existsByEmail이 false를 반환한다.")
    void existsByEmail_nonExistingEmail_returnsFalse() {
        // given
        insertMember("other@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("탈퇴 처리되어 이메일이 익명화된 회원의 이전 이메일은 existsByEmail이 false를 반환한다.")
    void existsByEmail_withdrawnMemberOriginalEmail_returnsFalse() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + memberId, "withdrawn_" + memberId, memberId
        );

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("DB에 동일한 닉네임이 존재하면 existsByNickname이 true를 반환한다.")
    void existsByNickname_existingNickname_returnsTrue() {
        // given
        insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNickname("모먼트유저");

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("DB에 동일한 닉네임이 존재하지 않으면 existsByNickname이 false를 반환한다.")
    void existsByNickname_nonExistingNickname_returnsFalse() {
        // given
        insertMember("user@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNickname("모먼트유저");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("본인의 현재 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 false를 반환한다.")
    void existsByNicknameAndMemberIdNot_ownCurrentNickname_returnsFalse() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("모먼트유저", memberId);

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("다른 회원이 사용 중인 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 true를 반환한다.")
    void existsByNicknameAndMemberIdNot_otherMemberNickname_returnsTrue() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임", "ACTIVE");
        insertMember("other@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("다른유저", memberId);

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("아무도 사용하지 않는 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 false를 반환한다.")
    void existsByNicknameAndMemberIdNot_unusedNickname_returnsFalse() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("새닉네임", memberId);

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("존재하는 회원 ID로 조회하면 회원 정보를 반환한다.")
    void findById_existingMember_returnsMember() {
        // given
        Long zoneId = insertZone("강남구");
        Long memberId = insertMemberWithZone("member1", zoneId);

        // when
        Optional<Member> result = memberMapper.findById(memberId);

        // then
        Member member = result.orElseThrow();
        assertThat(member.getMemberId()).isEqualTo(memberId);
        assertThat(member.getEmail()).isEqualTo("member1@momentseoul.com");
        assertThat(member.getNickname()).isEqualTo("member1");
        assertThat(member.getBirthDate()).isEqualTo(LocalDate.of(2000, 1, 1));
        assertThat(member.getGender()).isEqualTo(Gender.MALE);
        assertThat(member.getZoneId()).isEqualTo(zoneId);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    @DisplayName("존재하는 이메일로 조회하면 비밀번호와 상태를 포함한 회원 정보를 반환한다.")
    void findByEmail_existingEmail_returnsMember() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        Optional<Member> result = memberMapper.findByEmail("user@example.com");

        // then
        Member member = result.orElseThrow();
        assertThat(member.getMemberId()).isEqualTo(memberId);
        assertThat(member.getEmail()).isEqualTo("user@example.com");
        assertThat(member.getPassword()).isNotBlank();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    @DisplayName("존재하지 않는 이메일로 조회하면 빈 Optional을 반환한다.")
    void findByEmail_nonExistingEmail_returnsEmpty() {
        // given
        insertMember("other@example.com", "다른유저", "ACTIVE");

        // when
        Optional<Member> result = memberMapper.findByEmail("user@example.com");

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 회원 ID로 조회하면 빈 Optional을 반환한다.")
    void findById_nonExistingMember_returnsEmpty() {
        // given
        Long nonExistingMemberId = 999L;

        // when
        Optional<Member> result = memberMapper.findById(nonExistingMemberId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("등록 동네가 없는 회원은 zoneId가 null로 조회된다.")
    void findById_memberWithoutZone_returnsNullZoneId() {
        // given
        Long memberId = insertMemberWithZone("member1", null);

        // when
        Optional<Member> result = memberMapper.findById(memberId);

        // then
        assertThat(result.orElseThrow().getZoneId()).isNull();
    }

    @Test
    @DisplayName("등록 동네를 포함한 회원을 저장하면 PK가 생성되고 DB에서 동일하게 조회된다.")
    void save_memberWithZone_savesAndGeneratesMemberId() {
        // given
        Long zoneId = insertZone("강남구");
        Member member = Member.create(
                "signup@example.com",
                "가입유저",
                "$2a$10$encodedPassword",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                zoneId
        );

        // when
        memberMapper.save(member);

        // then
        assertThat(member.getMemberId()).isNotNull();
        Member saved = memberMapper.findById(member.getMemberId()).orElseThrow();
        assertThat(saved.getEmail()).isEqualTo("signup@example.com");
        assertThat(saved.getNickname()).isEqualTo("가입유저");
        assertThat(saved.getPassword()).isEqualTo("$2a$10$encodedPassword");
        assertThat(saved.getProfileImageUrl()).isEqualTo("/images/default-profile.png");
        assertThat(saved.getBirthDate()).isEqualTo(LocalDate.of(1998, 5, 10));
        assertThat(saved.getGender()).isEqualTo(Gender.MALE);
        assertThat(saved.getZoneId()).isEqualTo(zoneId);
        assertThat(saved.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("서울 비거주(zoneId가 null) 회원을 저장하면 DB에 zone_id가 NULL로 저장된다.")
    void save_memberWithoutZone_savesNullZoneId() {
        // given
        Member member = Member.create(
                "visitor@example.com",
                "비거주유저",
                "$2a$10$encodedPassword",
                LocalDate.of(2000, 1, 1),
                Gender.FEMALE,
                null
        );

        // when
        memberMapper.save(member);

        // then
        assertThat(member.getMemberId()).isNotNull();
        Member saved = memberMapper.findById(member.getMemberId()).orElseThrow();
        assertThat(saved.getZoneId()).isNull();
        assertThat(saved.getGender()).isEqualTo(Gender.FEMALE);
        assertThat(saved.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    @DisplayName("회원의 닉네임을 수정하면 대상 회원의 닉네임과 수정 일시만 DB에 반영된다.")
    void updateNickname_existingMember_updatesNicknameAndUpdatedAtInDb() {
        // given
        Long targetMemberId = insertMember("target@example.com", "기존닉네임", "ACTIVE");
        Long otherMemberId = insertMember("other@example.com", "다른유저", "ACTIVE");
        LocalDateTime pastTime = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbcTemplate.update(
                "UPDATE member SET updated_at = ? WHERE member_id = ?",
                pastTime, targetMemberId
        );

        Member member = memberMapper.findById(targetMemberId).orElseThrow();
        member.changeNickname("변경닉네임");

        // when
        memberMapper.updateNickname(member);

        // then
        Member updated = memberMapper.findById(targetMemberId).orElseThrow();
        assertThat(updated.getNickname()).isEqualTo("변경닉네임");
        assertThat(updated.getUpdatedAt()).isAfter(pastTime);

        Member other = memberMapper.findById(otherMemberId).orElseThrow();
        assertThat(other.getNickname()).isEqualTo("다른유저");
    }

    @Test
    @DisplayName("활성 회원의 비밀번호를 변경하면 1을 반환하고 DB의 비밀번호와 수정 일시가 갱신된다.")
    void updatePassword_activeMember_updatesPasswordAndUpdatedAt() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");
        LocalDateTime previousUpdatedAt = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbcTemplate.update(
                "UPDATE member SET updated_at = ? WHERE member_id = ?",
                previousUpdatedAt, memberId
        );
        Member member = memberMapper.findById(memberId).orElseThrow();
        member.changePassword("$2a$10$newEncodedPassword");

        // when
        int updated = memberMapper.updatePassword(member);

        // then
        assertThat(updated).isEqualTo(1);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getPassword()).isEqualTo("$2a$10$newEncodedPassword");
        assertThat(reloaded.getUpdatedAt()).isAfter(previousUpdatedAt);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원의 비밀번호를 변경하려 하면 0을 반환하고 DB의 비밀번호가 유지된다.")
    void updatePassword_inactiveMember_returnsZeroAndDoesNotUpdate() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");
        Member member = memberMapper.findById(memberId).orElseThrow();
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );
        member.changePassword("$2a$10$newEncodedPassword");

        // when
        int updated = memberMapper.updatePassword(member);

        // then
        assertThat(updated).isEqualTo(0);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getPassword()).isEqualTo("$2a$10$encodedPassword");
    }

    @Test
    @DisplayName("존재하지 않는 회원의 비밀번호를 변경하려 하면 0을 반환한다.")
    void updatePassword_nonExistingMember_returnsZero() {
        // given
        Member member = Member.create(
                "ghost@example.com",
                "없는유저",
                "$2a$10$newEncodedPassword",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null
        );

        // when
        int updated = memberMapper.updatePassword(member);

        // then
        assertThat(updated).isEqualTo(0);
    }

    @Test
    @DisplayName("존재하는 회원의 프로필 이미지를 수정하면 DB의 profile_image_url과 updated_at이 갱신된다.")
    void updateProfileImage_existingMember_updatesProfileImageUrlAndUpdatedAt() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저", "ACTIVE");
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update(
                "UPDATE member SET updated_at = ? WHERE member_id = ?",
                initialUpdatedAt, memberId
        );
        Member member = memberMapper.findById(memberId).orElseThrow();
        String newUrl = "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg";
        member.changeProfileImage(newUrl);

        // when
        int updatedRows = memberMapper.updateProfileImage(member);

        // then
        assertThat(updatedRows).isEqualTo(1);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getProfileImageUrl()).isEqualTo(newUrl);
        assertThat(reloaded.getUpdatedAt()).isAfter(initialUpdatedAt);
    }

    @Test
    @DisplayName("존재하지 않는 회원의 프로필 이미지를 수정하면 0건을 반환한다.")
    void updateProfileImage_nonExistingMember_returnsZero() {
        // given
        Member member = Member.create(
                "ghost@example.com",
                "없는유저",
                "$2a$10$encodedPassword",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null
        );
        ReflectionTestUtils.setField(member, "memberId", 999L);
        member.changeProfileImage("https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg");

        // when
        int updatedRows = memberMapper.updateProfileImage(member);

        // then
        assertThat(updatedRows).isZero();
    }

    @Test
    @DisplayName("활성 회원의 등록 동네를 변경하면 1을 반환하고 DB의 zone_id와 수정 일시가 갱신된다.")
    void updateZone_activeMember_updatesZoneIdAndUpdatedAt() {
        // given
        Long gangnamZoneId = insertZone("강남구");
        Long mapoZoneId = insertZone("마포구");
        Long memberId = insertMemberWithZone("member1", gangnamZoneId);
        LocalDateTime previousUpdatedAt = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbcTemplate.update(
                "UPDATE member SET updated_at = ? WHERE member_id = ?",
                previousUpdatedAt, memberId
        );
        Member member = memberMapper.findById(memberId).orElseThrow();
        member.changeZone(mapoZoneId);

        // when
        int updated = memberMapper.updateZone(member);

        // then
        assertThat(updated).isEqualTo(1);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getZoneId()).isEqualTo(mapoZoneId);
        assertThat(reloaded.getUpdatedAt()).isAfter(previousUpdatedAt);
    }

    @Test
    @DisplayName("활성 회원을 서울 비거주로 변경하면 1을 반환하고 DB의 zone_id가 NULL로 갱신된다.")
    void updateZone_clearedZone_updatesZoneIdToNull() {
        // given
        Long gangnamZoneId = insertZone("강남구");
        Long memberId = insertMemberWithZone("member1", gangnamZoneId);
        Member member = memberMapper.findById(memberId).orElseThrow();
        member.clearZone();

        // when
        int updated = memberMapper.updateZone(member);

        // then
        assertThat(updated).isEqualTo(1);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getZoneId()).isNull();
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원의 등록 동네를 변경하려 하면 0을 반환하고 DB의 zone_id가 유지된다.")
    void updateZone_inactiveMember_returnsZeroAndKeepsZoneId() {
        // given
        Long gangnamZoneId = insertZone("강남구");
        Long mapoZoneId = insertZone("마포구");
        Long memberId = insertMemberWithZone("member1", gangnamZoneId);
        Member member = memberMapper.findById(memberId).orElseThrow();
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );
        member.changeZone(mapoZoneId);

        // when
        int updated = memberMapper.updateZone(member);

        // then
        assertThat(updated).isZero();
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getZoneId()).isEqualTo(gangnamZoneId);
    }

    @Test
    @DisplayName("활성 회원의 탈퇴 정보를 업데이트하면 1을 반환하고 익명화 정보·상태·탈퇴 일시가 DB에 반영된다.")
    void updateWithdrawal_activeMember_updatesAnonymizedFieldsAndStatus() {
        // given
        Long memberId = insertMember("active@example.com", "활성유저", "ACTIVE");
        Member member = memberMapper.findById(memberId).orElseThrow();
        member.withdraw();

        // when
        int updated = memberMapper.updateWithdrawal(member);

        // then
        assertThat(updated).isEqualTo(1);
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getEmail()).isEqualTo("withdrawn_" + memberId);
        assertThat(reloaded.getNickname()).isEqualTo("withdrawn_" + memberId);
        assertThat(reloaded.getStatus()).isEqualTo(MemberStatus.INACTIVE);
        assertThat(reloaded.getDeletedAt()).isNotNull();
    }

    @Test
    @DisplayName("이미 비활성(INACTIVE)인 회원의 탈퇴 업데이트를 시도하면 0을 반환하고 기존 값이 유지된다.")
    void updateWithdrawal_alreadyInactiveMember_returnsZeroAndKeepsExistingValues() {
        // given
        Long memberId = insertMember("inactive@example.com", "탈퇴유저", "INACTIVE");
        Member withdrawalCandidate = Member.create(
                "temp@example.com", "임시유저", "$2a$10$encodedPassword", LocalDate.of(1998, 5, 10), Gender.MALE, null
        );
        ReflectionTestUtils.setField(withdrawalCandidate, "memberId", memberId);
        withdrawalCandidate.withdraw();

        // when
        int updated = memberMapper.updateWithdrawal(withdrawalCandidate);

        // then
        assertThat(updated).isZero();
        Member reloaded = memberMapper.findById(memberId).orElseThrow();
        assertThat(reloaded.getEmail()).isEqualTo("inactive@example.com");
        assertThat(reloaded.getNickname()).isEqualTo("탈퇴유저");
        assertThat(reloaded.getStatus()).isEqualTo(MemberStatus.INACTIVE);
    }

    @Test
    @DisplayName("존재하지 않는 회원 ID로 탈퇴 업데이트를 시도하면 0을 반환한다.")
    void updateWithdrawal_nonExistingMember_returnsZero() {
        // given
        Member nonExisting = Member.create(
                "ghost@example.com", "없는유저", "$2a$10$encodedPassword", LocalDate.of(1998, 5, 10), Gender.MALE, null
        );
        ReflectionTestUtils.setField(nonExisting, "memberId", 999999L);
        nonExisting.withdraw();

        // when
        int updated = memberMapper.updateWithdrawal(nonExisting);

        // then
        assertThat(updated).isZero();
    }

    private Long insertMember(String email, String nickname, String status) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?)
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
            ps.setString(7, status);
            ps.setObject(8, now);
            ps.setObject(9, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Long insertZone(String zoneName) {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName,
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMemberWithZone(String nickname, Long zoneId) {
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