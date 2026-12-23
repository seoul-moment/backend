package com.momentseoul.momentseoul.comment.controller.dto.response;

import com.momentseoul.momentseoul.comment.domain.Comment;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

// 댓글 목록의 원 댓글 1건 응답 DTO (하위 대댓글을 작성순으로 포함)
public record CommentResponse(
        Long commentId,
        String authorNickname,
        String authorProfileImageUrl,
        ResidentType residentType,
        String content,
        boolean mine,
        boolean edited,
        OffsetDateTime createdAt,
        List<CommentReplyResponse> replies
) {

    public static CommentResponse of(
            Comment comment,
            Member author,
            List<CommentReplyResponse> replies,
            Long requesterId,
            ZoneId timeZone
    ) {
        String authorNickname = author.getDisplayNickname();
        String authorProfileImageUrl = author.getDisplayProfileImageUrl();
        boolean mine = comment.isWrittenBy(requesterId);
        boolean edited = !(comment.getCreatedAt().equals(comment.getUpdatedAt()));
        OffsetDateTime createdAt = comment.getCreatedAt().atZone(timeZone).toOffsetDateTime();

        return new CommentResponse(
                comment.getCommentId(),
                authorNickname,
                authorProfileImageUrl,
                comment.getResidentType(),
                comment.getContent(),
                mine,
                edited,
                createdAt,
                replies
        );
    }
}
