package com.momentseoul.momentseoul.comment.service;

import com.momentseoul.momentseoul.comment.domain.Comment;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.comment.mapper.CommentMapper;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.post.mapper.PostMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentMapper commentMapper;
    private final PostMapper postMapper;
    private final MemberMapper memberMapper;

    // ===================== 댓글 / 대댓글 작성 =====================

    @Transactional
    public Long createComment(Long memberId, Long zoneId, Long postId, Long parentCommentId, String content) {
        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 현재 위치 Zone 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 3. 회원 조회 → 탈퇴 여부 확인
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();

        // 4. 원 댓글 / 대댓글 생성 (본문 1~500자 검증, 대댓글은 부모 댓글 검증 및 depth 1 고정)
        Comment comment = (parentCommentId == null)
                ? Comment.create(postId, memberId, content)
                : Comment.createReply(postId, memberId, content, findParentComment(parentCommentId));

        // 5. 댓글 저장
        commentMapper.save(comment);

        return comment.getCommentId();
    }

    // ===================== 내부 헬퍼 =====================

    /**
     * 부모 댓글을 조회한다. 없거나 삭제된 댓글이면 404를 던진다.
     */
    private Comment findParentComment(Long parentCommentId) {
        return commentMapper.findById(parentCommentId)
                .orElseThrow(() -> new CoreException(CommentError.NOT_FOUND));
    }
}