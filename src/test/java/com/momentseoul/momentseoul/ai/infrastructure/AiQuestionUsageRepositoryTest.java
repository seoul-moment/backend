package com.momentseoul.momentseoul.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class AiQuestionUsageRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 12);

    private final AiQuestionUsageRepository aiQuestionUsageRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("제한보다 적게 사용했으면 사용 횟수가 1 늘어나고 TTL과 함께 저장된다.")
    void increaseIfBelow_belowLimit_increasesCountWithTtl() {
        // given
        Long memberId = 1L;

        // when
        boolean increased = aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 20);

        // then
        assertThat(increased).isTrue();
        assertThat(aiQuestionUsageRepository.count(memberId, TODAY)).isEqualTo(1);
        assertThat(redisTemplate.getExpire("ai:question-usage:1:2026-12-12", TimeUnit.SECONDS))
                .isPositive()
                .isLessThanOrEqualTo(Duration.ofDays(2).toSeconds());
    }

    @Test
    @DisplayName("제한만큼 사용했으면 false를 반환하고 사용 횟수가 늘어나지 않는다.")
    void increaseIfBelow_limitReached_returnsFalse() {
        // given
        Long memberId = 1L;
        aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 1);

        // when
        boolean increased = aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 1);

        // then
        assertThat(increased).isFalse();
        assertThat(aiQuestionUsageRepository.count(memberId, TODAY)).isEqualTo(1);
    }

    @Test
    @DisplayName("날짜가 바뀌면 사용 횟수를 0부터 다시 센다.")
    void increaseIfBelow_nextDay_startsFromZero() {
        // given
        Long memberId = 1L;
        aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 1);

        // when
        boolean increased = aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY.plusDays(1), 1);

        // then
        assertThat(increased).isTrue();
        assertThat(aiQuestionUsageRepository.count(memberId, TODAY.plusDays(1))).isEqualTo(1);
    }

    @Test
    @DisplayName("사용 횟수를 복구하면 1 줄어든다.")
    void decrease_usedOnce_decreasesCount() {
        // given
        Long memberId = 1L;
        aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 20);

        // when
        aiQuestionUsageRepository.decrease(memberId, TODAY);

        // then
        assertThat(aiQuestionUsageRepository.count(memberId, TODAY)).isZero();
    }

    @Test
    @DisplayName("동시에 여러 번 요청해도 제한 횟수까지만 성공한다.")
    void increaseIfBelow_concurrentRequests_neverExceedsLimit() throws Exception {
        // given
        Long memberId = 1L;
        List<Callable<Boolean>> requests = IntStream.range(0, 40)
                .<Callable<Boolean>>mapToObj(i -> () -> aiQuestionUsageRepository.increaseIfBelow(memberId, TODAY, 20))
                .toList();

        // when
        int successCount = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            for (Future<Boolean> result : executor.invokeAll(requests)) {
                successCount += result.get() ? 1 : 0;
            }
        }

        // then
        assertThat(successCount).isEqualTo(20);
        assertThat(aiQuestionUsageRepository.count(memberId, TODAY)).isEqualTo(20);
    }
}