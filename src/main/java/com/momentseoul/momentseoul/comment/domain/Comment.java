package com.momentseoul.momentseoul.comment.domain;

import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

import static java.util.Objects.requireNonNull;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Comment {
    private Long commentId;
    private Long postId;
    private Long memberId;
    private ResidentType residentType;
    private Long parentCommentId;
    private String content;
    private CommentStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 원 댓글
    public static Comment create(
            Long postId,
            Long memberId,
            ResidentType residentType,
            String content
    ) {
        validateContent(content);
        Comment comment = new Comment();
        comment.postId = requireNonNull(postId);
        comment.memberId = requireNonNull(memberId);
        comment.residentType = requireNonNull(residentType);
        comment.parentCommentId = null;
        comment.content = content;
        comment.status = CommentStatus.ACTIVE;
        LocalDateTime now = LocalDateTime.now();
        comment.createdAt = now;
        comment.updatedAt = now;
        return comment;
    }

    // 대댓글
    public static Comment createReply(
            Long postId,
            Long memberId,
            ResidentType residentType,
            String content,
            Comment parent
    ) {
        requireNonNull(parent);
        parent.validateActive();
        parent.validateSamePost(postId);
        Comment reply = create(postId, memberId, residentType, content);
        // 대댓글 다는 댓글 a가 이미 대댓글이면 a의 원 댓글 id 사용
        reply.parentCommentId = parent.isReply() ? parent.parentCommentId : parent.commentId;
        return reply;
    }

    public boolean isReply() {
        return parentCommentId != null;
    }

    public boolean isActive() {
        return this.status == CommentStatus.ACTIVE;
    }

    public boolean isDeleted() {
        return this.status == CommentStatus.DELETED;
    }

    public boolean isWrittenBy(Long memberId) {
        return this.memberId.equals(memberId);
    }

    public void update(Long requesterId, String newContent) {
        validateActive();
        validateOwner(requesterId);
        validateContent(newContent);
        this.content = newContent;
        this.updatedAt = LocalDateTime.now();
    }

    public void delete(Long requesterId) {
        validateActive();
        validateOwner(requesterId);
        this.status = CommentStatus.DELETED;
        this.updatedAt = LocalDateTime.now();
    }

    public void validateActive() {
        if (isDeleted()) {
            throw new CoreException(CommentError.NOT_FOUND);
        }
    }

    private void validateOwner(Long requesterId) {
        if (!isWrittenBy(requesterId)) {
            throw new CoreException(CommentError.NOT_COMMENT_OWNER);
        }
    }

    private void validateSamePost(Long postId) {
        if (!this.postId.equals(postId)) {
            throw new CoreException(CommentError.INVALID_PARENT_COMMENT);
        }
    }

    public static void validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new CoreException(CommentError.INVALID_CONTENT);
        }
        // codePointCount: 이모지가 포함된 문자열의 정확한 글자 수 카운팅 (이모지 1개 -> length는 2개로 카운팅)
        int length = content.codePointCount(0, content.length());
        if (length < 1 || length > 500) {
            throw new CoreException(CommentError.INVALID_CONTENT);
        }
    }
}

