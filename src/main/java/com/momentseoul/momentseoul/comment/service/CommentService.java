package com.momentseoul.momentseoul.comment.service;

import com.momentseoul.momentseoul.comment.controller.dto.response.CommentListResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentReplyResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentResponse;
import com.momentseoul.momentseoul.comment.domain.Comment;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.comment.mapper.CommentMapper;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.post.mapper.PostMapper;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentMapper commentMapper;
    private final PostMapper postMapper;
    private final MemberMapper memberMapper;
    private final Clock clock;

    // ===================== 댓글 목록 조회 =====================

    @Transactional(readOnly = true)
    public CommentListResponse getComments(Long memberId, Long zoneId, Long postId) {
        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 열람 가능 여부 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 3. 게시글의 ACTIVE 댓글 전체 조회 (원 댓글·대댓글, 작성 일시 오름차순)
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // 4. 작성자 조회 (탈퇴 회원도 row는 남아 있으므로 조회됨 → "탈퇴한 회원"으로 표시)
        Map<Long, Member> authors = findAuthors(comments);
        ZoneId timeZone = clock.getZone();

        // 5. 대댓글을 원 댓글 ID별로 묶기 (작성순 유지)
        Map<Long, List<CommentReplyResponse>> repliesByParentId = comments.stream()
                .filter(Comment::isReply)
                .collect(Collectors.groupingBy(
                        Comment::getParentCommentId,
                        Collectors.mapping(
                                reply -> CommentReplyResponse.of(
                                        reply, authors.get(reply.getMemberId()), memberId, timeZone),
                                Collectors.toList()
                        )
                ));

        // 6. 원 댓글 작성순으로 하위 대댓글을 붙여 계층 구조 응답 생성
        List<CommentResponse> rootComments = comments.stream()
                .filter(comment -> !comment.isReply())
                .map(comment -> CommentResponse.of(
                        comment,
                        authors.get(comment.getMemberId()),
                        repliesByParentId.getOrDefault(comment.getCommentId(), List.of()),
                        memberId,
                        timeZone
                ))
                .toList();

        return CommentListResponse.of(rootComments);
    }

    // ===================== 댓글 / 대댓글 작성 =====================

    @Transactional
    public Long createComment(Long memberId, Long zoneId, Long postId, Long parentCommentId, String content) {
        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 현재 위치 Zone 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 3. 회원 조회 → 탈퇴 여부 확인 후 주민/방문객 판정
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();
        ResidentType residentType = member.determineResidentType(zoneId);

        // 4. 원 댓글 / 대댓글 생성 (본문 1~500자 검증, 대댓글은 부모 댓글 검증 및 depth 1 고정)
        Comment comment = (parentCommentId == null)
                ? Comment.create(postId, memberId, residentType, content)
                : Comment.createReply(postId, memberId, residentType, content, findParentComment(parentCommentId));

        // 5. 댓글 저장
        commentMapper.save(comment);

        return comment.getCommentId();
    }

    // ===================== 댓글 / 대댓글 수정 =====================

    @Transactional
    public void updateComment(Long memberId, Long zoneId, Long commentId, String content) {
        // 1. 댓글 조회 → 없거나 삭제된 댓글이면 404
        Comment comment = commentMapper.findById(commentId)
                .orElseThrow(() -> new CoreException(CommentError.NOT_FOUND));

        // 2. 댓글이 속한 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(comment.getPostId())
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 3. 현재 위치 Zone 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 4. 작성자 본인·본문(1~500자) 검증 후 본문과 수정 일시 변경 (Domain)
        comment.update(memberId, content);

        // 5. 변경된 본문과 수정 일시를 DB에 반영
        commentMapper.updateContent(comment);
    }

    // ===================== 댓글 / 대댓글 삭제 =====================

    @Transactional
    public void deleteComment(Long memberId, Long zoneId, Long commentId) {
        // 1. 댓글 조회 → 없거나 이미 삭제된 댓글이면 404
        Comment comment = commentMapper.findById(commentId)
                .orElseThrow(() -> new CoreException(CommentError.NOT_FOUND));

        // 2. 댓글이 속한 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(comment.getPostId())
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 3. 현재 위치 Zone 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 4. 작성자 본인 검증 후 soft delete (Domain)
        comment.delete(memberId);

        // 5. 변경된 댓글 상태를 DB에 반영
        commentMapper.updateStatus(comment);

        // 6. 원 댓글이면 하위 대댓글도 모두 soft delete (원 댓글과 같은 삭제 시각 사용)
        if (!comment.isReply()) {
            commentMapper.deleteAllByParentCommentId(comment.getCommentId(), comment.getUpdatedAt());
        }
    }

    // ===================== 내부 헬퍼 =====================

    /**
     * 부모 댓글을 조회한다. 없거나 삭제된 댓글이면 404를 던진다.
     */
    private Comment findParentComment(Long parentCommentId) {
        return commentMapper.findById(parentCommentId)
                .orElseThrow(() -> new CoreException(CommentError.NOT_FOUND));
    }

    /**
     * 댓글 작성자를 회원 ID별로 한 번씩만 조회해 Map으로 반환한다.
     */
    private Map<Long, Member> findAuthors(List<Comment> comments) {
        return comments.stream()
                .map(Comment::getMemberId)
                .distinct()
                .collect(Collectors.toMap(
                        Function.identity(),
                        authorId -> memberMapper.findById(authorId)
                                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND))
                ));
    }
}