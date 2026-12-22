package com.momentseoul.momentseoul.ai.controller.dto.response;

import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import java.time.OffsetDateTime;
import java.time.ZoneId;

// AI 답변의 근거 게시글 1건 응답 DTO
// 작성 위치(latitude, longitude)는 노출 금지 → 필드 자체를 두지 않습니다. (docs/domain/post.md 조회 규칙)
public record AiAnswerPostResponse(
        Long postId,
        String authorNickname,
        ResidentType residentType,
        String content,
        OffsetDateTime createdAt
) {

    public static AiAnswerPostResponse of(Post post, Member author, ZoneId timeZone) {
        return new AiAnswerPostResponse(
                post.getPostId(),
                author.getDisplayNickname(),
                post.getResidentType(),
                post.getContent(),
                post.getCreatedAt().atZone(timeZone).toOffsetDateTime()
        );
    }
}