package com.momentseoul.momentseoul.post.controller.dto.response;

import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

// 게시글 상세 조회 응답 DTO
// 작성 위치(latitude, longitude)는 노출 금지 → 필드 자체를 두지 않습니다. (docs/domain/post.md 조회 규칙)
public record PostDetailResponse(
        Long postId,
        String zoneName,
        String authorNickname,
        String authorProfileImageUrl,
        ResidentType residentType,
        String content,
        List<String> imageUrls,
        long likeCount,
        boolean liked,
        boolean mine,
        boolean edited,
        OffsetDateTime createdAt
) {

    public static PostDetailResponse of(
            Post post,
            String zoneName,
            Member author,
            List<String> imageUrls,
            long likeCount,
            boolean liked,
            Long requesterId,
            ZoneId timeZone
    ) {
        String authorNickname = author.getDisplayNickname();
        String authorProfileImageUrl = author.getDisplayProfileImageUrl();
        ResidentType residentType = post.getResidentType();
        boolean mine = post.isWrittenBy(requesterId);
        boolean edited = !(post.getCreatedAt().equals(post.getUpdatedAt()));
        OffsetDateTime createdAt = post.getCreatedAt().atZone(timeZone).toOffsetDateTime();

        return new PostDetailResponse(
                post.getPostId(),
                zoneName,
                authorNickname,
                authorProfileImageUrl,
                residentType,
                post.getContent(),
                imageUrls,
                likeCount,
                liked,
                mine,
                edited,
                createdAt
        );
    }
}