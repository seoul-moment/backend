package com.momentseoul.momentseoul.ai.infrastructure;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AiQuestionUsageRepository {

    // 동시 요청이 제한을 넘지 못하도록 확인과 증가를 한 번에 처리한다
    private static final RedisScript<Boolean> INCREASE_IF_BELOW_LIMIT = RedisScript.of("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count >= tonumber(ARGV[1]) then
                return false
            end
            redis.call('INCR', KEYS[1])
            redis.call('EXPIRE', KEYS[1], ARGV[2])
            return true
            """, Boolean.class);

    private final StringRedisTemplate redisTemplate;

    /**
     * 사용 횟수가 limit보다 적으면 1 늘리고 true를, 이미 limit에 도달했으면 false를 반환한다.
     */
    public boolean increaseIfBelow(Long memberId, LocalDate date, int limit) {
        // 날짜별 키이므로 자정에 새 키로 시작한다. TTL은 자정 직후의 횟수 복구보다 먼저 만료되지 않도록 2일로 둔다.
        Boolean increased = redisTemplate.execute(
                INCREASE_IF_BELOW_LIMIT,
                List.of(key(memberId, date)),
                String.valueOf(limit),
                String.valueOf(Duration.ofDays(2).toSeconds())
        );
        return Boolean.TRUE.equals(increased);
    }

    public void decrease(Long memberId, LocalDate date) {
        redisTemplate.opsForValue().decrement(key(memberId, date));
    }

    public int count(Long memberId, LocalDate date) {
        String count = redisTemplate.opsForValue().get(key(memberId, date));
        return count == null ? 0 : Integer.parseInt(count);
    }

    private String key(Long memberId, LocalDate date) {
        return "ai:question-usage:" + memberId + ":" + date;
    }
}