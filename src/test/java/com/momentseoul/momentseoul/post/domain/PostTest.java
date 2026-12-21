package com.momentseoul.momentseoul.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.exception.PostError;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class PostTest {

    private static final Long WRITER_ID = 1L;
    private static final Long OTHER_MEMBER_ID = 2L;
    private static final Long POST_ZONE_ID = 10L;
    private static final Long OTHER_ZONE_ID = 20L;

    @Test
    @DisplayName("필수 정보를 모두 입력해 게시글을 생성하면 ACTIVE 상태로 초기화된다.")
    void create_validInput_createsActivePost() {
        // given
        String content = "망원동 맛집 추천합니다";

        // when
        Post post = Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, content, 37.5558, 126.9105);

        // then
        assertThat(post.getPostId()).isNull();
        assertThat(post.getMemberId()).isEqualTo(WRITER_ID);
        assertThat(post.getResidentType()).isEqualTo(ResidentType.RESIDENT);
        assertThat(post.getZoneId()).isEqualTo(POST_ZONE_ID);
        assertThat(post.getContent()).isEqualTo(content);
        assertThat(post.getLatitude()).isEqualTo(37.5558);
        assertThat(post.getLongitude()).isEqualTo(126.9105);
        assertThat(post.getStatus()).isEqualTo(PostStatus.ACTIVE);
        assertThat(post.isActive()).isTrue();
        assertThat(post.isDeleted()).isFalse();
        assertThat(post.getCreatedAt()).isNotNull();
        assertThat(post.getUpdatedAt()).isEqualTo(post.getCreatedAt());
    }

    @Test
    @DisplayName("본문이 1자이면 게시글이 정상 생성된다.")
    void create_contentWithOneCharacter_createsPost() {
        // given
        String content = "a";

        // when
        Post post = Post.create(WRITER_ID, ResidentType.VISITOR, POST_ZONE_ID, content, 37.5558, 126.9105);

        // then
        assertThat(post.getContent()).isEqualTo(content);
    }

    @Test
    @DisplayName("본문이 1000자이면 게시글이 정상 생성된다.")
    void create_contentWith1000Characters_createsPost() {
        // given
        String content = "가".repeat(1000);

        // when
        Post post = Post.create(WRITER_ID, ResidentType.VISITOR, POST_ZONE_ID, content, 37.5558, 126.9105);

        // then
        assertThat(post.getContent()).hasSize(1000);
    }

    @Test
    @DisplayName("이모지 1000개로 이루어진 본문은 1000자로 계산되어 게시글이 정상 생성된다.")
    void create_contentWith1000Emojis_countsByCodePoint() {
        // given
        String content = "😀".repeat(1000);

        // when
        Post post = Post.create(WRITER_ID, ResidentType.VISITOR, POST_ZONE_ID, content, 37.5558, 126.9105);

        // then
        assertThat(post.getContent().codePointCount(0, post.getContent().length())).isEqualTo(1000);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t", "\n"})
    @DisplayName("본문이 null이거나 비어 있거나 공백만으로 이루어져 있으면 INVALID_CONTENT 예외가 발생한다.")
    void create_nullOrBlankContent_throwsInvalidContent(String invalidContent) {
        // given & when & then
        assertThatThrownBy(() -> Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, invalidContent, 37.5558, 126.9105))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("본문이 1000자를 초과하면 INVALID_CONTENT 예외가 발생한다.")
    void create_contentOver1000Characters_throwsInvalidContent() {
        // given
        String tooLongContent = "가".repeat(1001);

        // when & then
        assertThatThrownBy(() -> Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, tooLongContent, 37.5558, 126.9105))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("작성자 ID 없이 게시글을 생성하면 NullPointerException이 발생한다.")
    void create_nullMemberId_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> Post.create(null, ResidentType.RESIDENT, POST_ZONE_ID, "본문", 37.5558, 126.9105))
                .isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 5})
    @DisplayName("이미지 개수가 0개 이상 5개 이하이면 유효성 검증을 통과한다.")
    void validateImageCount_withinRange_passes(int imageCount) {
        // given & when & then
        assertThatCode(() -> Post.validateImageCount(imageCount)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 6})
    @DisplayName("이미지 개수가 0개 미만이거나 5개를 초과하면 INVALID_IMAGE_COUNT 예외가 발생한다.")
    void validateImageCount_outOfRange_throwsInvalidImageCount(int imageCount) {
        // given & when & then
        assertThatThrownBy(() -> Post.validateImageCount(imageCount))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_IMAGE_COUNT);
    }

    @Test
    @DisplayName("게시글 작성자 ID로 확인하면 작성자 본인으로 판정한다.")
    void isWrittenBy_writerId_returnsTrue() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThat(post.isWrittenBy(WRITER_ID)).isTrue();
    }

    @Test
    @DisplayName("다른 회원 ID로 확인하면 작성자 본인이 아니라고 판정한다.")
    void isWrittenBy_otherMemberId_returnsFalse() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThat(post.isWrittenBy(OTHER_MEMBER_ID)).isFalse();
    }

    @Test
    @DisplayName("게시글이 작성된 Zone으로 확인하면 같은 Zone으로 판정한다.")
    void isInZone_postZoneId_returnsTrue() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThat(post.isInZone(POST_ZONE_ID)).isTrue();
    }

    @Test
    @DisplayName("다른 Zone으로 확인하면 같은 Zone이 아니라고 판정한다.")
    void isInZone_otherZoneId_returnsFalse() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThat(post.isInZone(OTHER_ZONE_ID)).isFalse();
    }

    @Test
    @DisplayName("작성자가 같은 Zone에서 규칙에 맞는 본문으로 수정하면 본문과 수정 일시가 갱신된다.")
    void update_ownerInSameZone_updatesContentAndUpdatedAt() {
        // given
        Post post = createPersistedPost(100L);
        LocalDateTime pastTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        ReflectionTestUtils.setField(post, "updatedAt", pastTime);

        // when
        post.update(WRITER_ID, POST_ZONE_ID, "수정된 본문");

        // then
        assertThat(post.getContent()).isEqualTo("수정된 본문");
        assertThat(post.getUpdatedAt()).isAfter(pastTime);
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 수정하면 NOT_POST_OWNER 예외가 발생한다.")
    void update_notOwner_throwsNotPostOwner() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.update(OTHER_MEMBER_ID, POST_ZONE_ID, "수정된 본문"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_POST_OWNER);
    }

    @Test
    @DisplayName("현재 위치 Zone이 게시글의 Zone과 다르면 수정 시 ZONE_MISMATCH 예외가 발생한다.")
    void update_differentZone_throwsZoneMismatch() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.update(WRITER_ID, OTHER_ZONE_ID, "수정된 본문"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("삭제된 게시글을 수정하면 NOT_FOUND 예외가 발생한다.")
    void update_deletedPost_throwsNotFound() {
        // given
        Post post = createDeletedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.update(WRITER_ID, POST_ZONE_ID, "수정된 본문"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("1000자를 초과하는 본문으로 수정하면 INVALID_CONTENT 예외가 발생한다.")
    void update_contentOver1000Characters_throwsInvalidContent() {
        // given
        Post post = createPersistedPost(100L);
        String tooLongContent = "가".repeat(1001);

        // when & then
        assertThatThrownBy(() -> post.update(WRITER_ID, POST_ZONE_ID, tooLongContent))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("작성자가 같은 Zone에서 게시글을 삭제하면 상태가 DELETED로 변경되고 수정 일시가 갱신된다.")
    void delete_ownerInSameZone_changesStatusToDeletedAndUpdatesUpdatedAt() {
        // given
        Post post = createPersistedPost(100L);
        LocalDateTime pastTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        ReflectionTestUtils.setField(post, "updatedAt", pastTime);

        // when
        post.delete(WRITER_ID, POST_ZONE_ID);

        // then
        assertThat(post.getStatus()).isEqualTo(PostStatus.DELETED);
        assertThat(post.isDeleted()).isTrue();
        assertThat(post.isActive()).isFalse();
        assertThat(post.getUpdatedAt()).isAfter(pastTime);
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 삭제하면 NOT_POST_OWNER 예외가 발생한다.")
    void delete_notOwner_throwsNotPostOwner() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.delete(OTHER_MEMBER_ID, POST_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_POST_OWNER);
    }

    @Test
    @DisplayName("현재 위치 Zone이 게시글의 Zone과 다르면 삭제 시 ZONE_MISMATCH 예외가 발생한다.")
    void delete_differentZone_throwsZoneMismatch() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.delete(WRITER_ID, OTHER_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("이미 삭제된 게시글을 다시 삭제하면 NOT_FOUND 예외가 발생한다.")
    void delete_deletedPost_throwsNotFound() {
        // given
        Post post = createDeletedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.delete(WRITER_ID, POST_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("이미 삭제된 게시글을 다른 Zone에서 삭제하면 ZONE_MISMATCH가 아닌 NOT_FOUND 예외가 발생한다.")
    void delete_deletedPostInOtherZone_throwsNotFound() {
        // given
        Post post = createDeletedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.delete(WRITER_ID, OTHER_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("현재 위치 Zone이 게시글의 Zone과 같으면 열람 검증을 통과한다.")
    void validateReadableIn_sameZone_passes() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatCode(() -> post.validateReadableIn(POST_ZONE_ID)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("현재 위치 Zone이 게시글의 Zone과 다르면 열람 시 ZONE_MISMATCH 예외가 발생한다.")
    void validateReadableIn_differentZone_throwsZoneMismatch() {
        // given
        Post post = createPersistedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.validateReadableIn(OTHER_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("삭제된 게시글을 열람하면 NOT_FOUND 예외가 발생한다.")
    void validateReadableIn_deletedPost_throwsNotFound() {
        // given
        Post post = createDeletedPost(100L);

        // when & then
        assertThatThrownBy(() -> post.validateReadableIn(POST_ZONE_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    private Post createPersistedPost(Long postId) {
        Post post = Post.create(WRITER_ID, ResidentType.RESIDENT, POST_ZONE_ID, "원래 본문", 37.5558, 126.9105);
        ReflectionTestUtils.setField(post, "postId", postId);
        return post;
    }

    private Post createDeletedPost(Long postId) {
        Post post = createPersistedPost(postId);
        post.delete(WRITER_ID, POST_ZONE_ID);
        return post;
    }
}