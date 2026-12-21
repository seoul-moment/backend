package com.momentseoul.momentseoul.post.controller.dto.response;

import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

// 피드 목록의 게시글 1건 응답 DTO
// 작성 위치(latitude, longitude)는 노출 금지 → 필드 자체를 두지 않습니다. (docs/domain/post.md 조회 규칙)
public record PostFeedItemResponse(
        Long postId,
        String authorNickname,
        String authorProfileImageUrl,
        ResidentType residentType,
        String content,
        String thumbnailUrl,
        int imageCount,
        long likeCount,
        boolean liked,
        long commentCount,
        OffsetDateTime createdAt
) {

    public static PostFeedItemResponse of(
            Post post,
            Member author,
            List<String> imageUrls,
            long likeCount,
            boolean liked,
            long commentCount,
            ZoneId timeZone
    ) {
        String authorNickname = author.getDisplayNickname();
        String authorProfileImageUrl = author.getDisplayProfileImageUrl();
        String thumbnailUrl = imageUrls.isEmpty() ? null : imageUrls.getFirst();
        OffsetDateTime createdAt = post.getCreatedAt().atZone(timeZone).toOffsetDateTime();

        return new PostFeedItemResponse(
                post.getPostId(),
                authorNickname,
                authorProfileImageUrl,
                post.getResidentType(),
                post.getContent(),
                thumbnailUrl,
                imageUrls.size(),
                likeCount,
                liked,
                commentCount,
                createdAt
        );
    }
}