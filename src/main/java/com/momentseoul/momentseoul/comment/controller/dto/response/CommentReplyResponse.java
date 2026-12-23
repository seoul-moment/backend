package com.momentseoul.momentseoul.comment.controller.dto.response;

import com.momentseoul.momentseoul.comment.domain.Comment;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import java.time.OffsetDateTime;
import java.time.ZoneId;

// 댓글 목록의 대댓글(depth 1) 1건 응답 DTO
public record CommentReplyResponse(
        Long commentId,
        Long parentCommentId,
        String authorNickname,
        String authorProfileImageUrl,
        ResidentType residentType,
        String content,
        boolean mine,
        boolean edited,
        OffsetDateTime createdAt
) {

    public static CommentReplyResponse of(Comment reply, Member author, Long requesterId, ZoneId timeZone) {
        String authorNickname = author.getDisplayNickname();
        String authorProfileImageUrl = author.getDisplayProfileImageUrl();
        boolean mine = reply.isWrittenBy(requesterId);
        boolean edited = !(reply.getCreatedAt().equals(reply.getUpdatedAt()));
        OffsetDateTime createdAt = reply.getCreatedAt().atZone(timeZone).toOffsetDateTime();

        return new CommentReplyResponse(
                reply.getCommentId(),
                reply.getParentCommentId(),
                authorNickname,
                authorProfileImageUrl,
                reply.getResidentType(),
                reply.getContent(),
                mine,
                edited,
                createdAt
        );
    }
}
