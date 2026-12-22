package com.momentseoul.momentseoul.postlike.service;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.post.mapper.PostMapper;
import com.momentseoul.momentseoul.postlike.controller.dto.response.PostLikeToggleResponse;
import com.momentseoul.momentseoul.postlike.domain.PostLike;
import com.momentseoul.momentseoul.postlike.mapper.PostLikeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PostLikeService {

    private final PostLikeMapper postLikeMapper;
    private final PostMapper postMapper;

    // ===================== 좋아요 / 좋아요 취소 (토글) =====================

    /**
     * 동시 요청으로 다른 트랜잭션이 먼저 커밋한 좋아요도 좋아요 수에 반영되도록 READ COMMITTED로 조회한다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PostLikeToggleResponse toggleLike(Long memberId, Long zoneId, Long postId) {
        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 현재 위치 Zone 검증 → 다른 Zone의 글이면 403 (좋아요·취소 모두 적용)
        post.validateReadableIn(zoneId);

        // 3. 이미 좋아요를 눌렀으면 취소(hard delete), 아니면 좋아요 생성
        boolean liked = postLikeMapper.existsByPostIdAndMemberId(postId, memberId)
                ? cancelLike(postId, memberId)
                : like(post, memberId, zoneId);

        // 4. 변경된 좋아요 수와 좋아요 여부 반환
        return PostLikeToggleResponse.of(liked, postLikeMapper.countByPostId(postId));
    }

    // ===================== 내부 헬퍼 =====================

    /**
     * 좋아요를 삭제(hard delete)하고 좋아요 여부 false를 반환한다.
     */
    private boolean cancelLike(Long postId, Long memberId) {
        postLikeMapper.deleteByPostIdAndMemberId(postId, memberId);
        return false;
    }

    /**
     * 좋아요를 저장하고 좋아요 여부 true를 반환한다.
     * 동시 요청으로 같은 좋아요가 먼저 저장되면 (post_id, member_id) Unique 제약 위반이 발생하며,
     * 이미 좋아요가 반영된 상태이므로 중복 저장 없이 좋아요 여부 true를 반환한다.
     */
    private boolean like(Post post, Long memberId, Long zoneId) {
        try {
            postLikeMapper.save(PostLike.create(post, memberId, zoneId));
        } catch (DuplicateKeyException e) {
            // 동시 요청으로 이미 저장된 좋아요 → 중복 저장하지 않고 좋아요 상태 유지
        }
        return true;
    }
}