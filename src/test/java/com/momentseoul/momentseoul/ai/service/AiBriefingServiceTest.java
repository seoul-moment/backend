package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.momentseoul.momentseoul.ai.controller.dto.response.AiBriefingResponse;
import com.momentseoul.momentseoul.ai.domain.AiBriefing;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.ai.infrastructure.AiBriefingRepository;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.LongStream;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ServiceTest
@RequiredArgsConstructor
class AiBriefingServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);

    private final AiBriefingService aiBriefingService;
    private final AiBriefingRepository aiBriefingRepository;
    private final ZoneService zoneService;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    @MockitoBean
    private AiBriefingGenerator aiBriefingGenerator;

    private Zone gangnam;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnam = zoneService.verifyZone(37.5045, 127.0490);
        jdbcTemplate.update("""
                INSERT INTO member (member_id, email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES (1, 'a@test.com', '작성자', 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """);
    }

    @Test
    @DisplayName("저장된 브리핑이 없으면 새로 생성해 반환하고 Redis에 저장한다.")
    void getBriefing_notCached_generatesAndSaves() {
        // given
        insertPost(1L, NOW.minusDays(1));
        given(aiBriefingGenerator.generate(eq("강남구"), anyList())).willReturn("카페 이야기가 많아요.");

        // when
        AiBriefingResponse response = aiBriefingService.getBriefing(gangnam);

        // then
        assertThat(response.summary()).isEqualTo("카페 이야기가 많아요.");
        assertThat(response.generatedAt()).isEqualTo(OffsetDateTime.of(NOW, ZoneOffset.ofHours(9)));
        assertThat(aiBriefingRepository.findByZoneId(gangnam.getZoneId()))
                .contains(new AiBriefing("카페 이야기가 많아요.", NOW));
    }

    @Test
    @DisplayName("저장된 브리핑이 있으면 LLM을 호출하지 않고 저장된 내용을 반환한다.")
    void getBriefing_cached_returnsCachedWithoutLlm() {
        // given
        insertPost(1L, NOW.minusDays(1));
        LocalDateTime generatedAt = NOW.minusMinutes(10);
        aiBriefingRepository.save(
                gangnam.getZoneId(), new AiBriefing("저장된 브리핑", generatedAt), Duration.ofMinutes(20));

        // when
        AiBriefingResponse response = aiBriefingService.getBriefing(gangnam);

        // then
        assertThat(response.summary()).isEqualTo("저장된 브리핑");
        assertThat(response.generatedAt()).isEqualTo(OffsetDateTime.of(generatedAt, ZoneOffset.ofHours(9)));
        verify(aiBriefingGenerator, never()).generate(anyString(), anyList());
    }

    @Test
    @DisplayName("7일이 지나지 않은 게시글만 LLM에 전달한다.")
    void getBriefing_oldPosts_areExcluded() {
        // given
        insertPost(1L, NOW.minusDays(7));
        insertPost(2L, NOW.minusDays(7).minusSeconds(1));
        given(aiBriefingGenerator.generate(eq("강남구"), anyList())).willReturn("요약");

        // when
        aiBriefingService.getBriefing(gangnam);

        // then
        assertThat(capturePosts()).extracting(Post::getPostId).containsExactly(1L);
    }

    @Test
    @DisplayName("게시글이 50건보다 많으면 최신 50건만 LLM에 전달한다.")
    void getBriefing_manyPosts_usesLatest50() {
        // given
        LongStream.rangeClosed(1, 51).forEach(id -> insertPost(id, NOW.minusMinutes(id)));
        given(aiBriefingGenerator.generate(eq("강남구"), anyList())).willReturn("요약");

        // when
        aiBriefingService.getBriefing(gangnam);

        // then
        assertThat(capturePosts()).hasSize(50).extracting(Post::getPostId).doesNotContain(51L);
    }

    @Test
    @DisplayName("최근 게시글이 없으면 LLM을 호출하지 않고 안내 문구를 반환하며 저장하지 않는다.")
    void getBriefing_noRecentPost_returnsGuideWithoutSaving() {
        // given (게시글 없음)

        // when
        AiBriefingResponse response = aiBriefingService.getBriefing(gangnam);

        // then
        assertThat(response.summary()).isEqualTo("아직 동네에 올라온 이야기가 없어요.");
        assertThat(aiBriefingRepository.findByZoneId(gangnam.getZoneId())).isEmpty();
        verify(aiBriefingGenerator, never()).generate(anyString(), anyList());
    }

    @Test
    @DisplayName("브리핑 생성에 실패하면 ANSWER_UNAVAILABLE 예외가 발생하고 저장하지 않는다.")
    void getBriefing_generationFails_throwsExceptionWithoutSaving() {
        // given
        insertPost(1L, NOW.minusDays(1));
        given(aiBriefingGenerator.generate(eq("강남구"), anyList()))
                .willThrow(new CoreException(AiError.ANSWER_UNAVAILABLE));

        // when & then
        assertThatThrownBy(() -> aiBriefingService.getBriefing(gangnam))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
        assertThat(aiBriefingRepository.findByZoneId(gangnam.getZoneId())).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private List<Post> capturePosts() {
        ArgumentCaptor<List<Post>> posts = ArgumentCaptor.forClass(List.class);
        verify(aiBriefingGenerator).generate(eq("강남구"), posts.capture());
        return posts.getValue();
    }

    private void insertPost(Long postId, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                INSERT INTO post (post_id, member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                VALUES (?, 1, 'VISITOR', ?, '본문', 37.5045, 127.0490, 'ACTIVE', ?, ?)
                """, postId, gangnam.getZoneId(), createdAt, createdAt);
    }
}
