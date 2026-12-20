package com.momentseoul.momentseoul.postlike.domain;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.exception.PostError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PostLikeTest {

    private static final Long POST_ID = 1L;
    private static final Long WRITER_ID = 2L;
    private static final Long MEMBER_ID = 3L;
    private static final Long POST_ZONE_ID = 10L;
    private static final Long OTHER_ZONE_ID = 20L;

    @Test
    @DisplayName("같은 Zone에서 삭제되지 않은 게시글에 좋아요를 생성하면 게시글 ID, 회원 ID, 생성 일시가 초기화된다.")
    void create_activePostInSameZone_createsPostLike() {
        // given
        Post post = createPersistedPost();

        // when
        PostLike postLike = PostLike.create(post, MEMBER_ID, POST_ZONE_ID);

        // then
        assertThat(postLike.getPostLikeId()).isNull();
        assertThat(postLike.getPostId()).isEqualTo(POST_ID);
        assertThat(postLike.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(postLike.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("삭제된 게시글에 좋아요를 생성하면 NOT_FOUND 예외가 발생한다.")
    void create_deletedPost_throwsNotFound() {
        // given
        Post post = createPersistedPost();
        post.delete(WRITER_ID, POST_ZONE_ID);

        // when & then
        assertThatThrownBy(() -> PostLike.create(post, MEMBER_ID, POST_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("현재 위치 Zone이 게시글의 Zone과 다르면 ZONE_MISMATCH 예외가 발생한다.")
    void create_otherZone_throwsZoneMismatch() {
        // given
        Post post = createPersistedPost();

        // when & then
        assertThatThrownBy(() -> PostLike.create(post, MEMBER_ID, OTHER_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("게시글 없이 좋아요를 생성하면 NullPointerException이 발생한다.")
    void create_nullPost_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> PostLike.create(null, MEMBER_ID, POST_ZONE_ID))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("저장되지 않아 ID가 없는 게시글에 좋아요를 생성하면 NullPointerException이 발생한다.")
    void create_postWithoutId_throwsNullPointerException() {
        // given
        Post post = Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, "게시글 본문", 37.4979, 127.0276);

        // when & then
        assertThatThrownBy(() -> PostLike.create(post, MEMBER_ID, POST_ZONE_ID))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("회원 ID 없이 좋아요를 생성하면 NullPointerException이 발생한다.")
    void create_nullMemberId_throwsNullPointerException() {
        // given
        Post post = createPersistedPost();

        // when & then
        assertThatThrownBy(() -> PostLike.create(post, null, POST_ZONE_ID))
                .isInstanceOf(NullPointerException.class);
    }

    private Post createPersistedPost() {
        Post post = Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, "게시글 본문", 37.4979, 127.0276);
        ReflectionTestUtils.setField(post, "postId", POST_ID);
        return post;
    }
}