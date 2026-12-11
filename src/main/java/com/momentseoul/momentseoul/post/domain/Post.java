package com.momentseoul.momentseoul.post.domain;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.exception.PostError;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

import static java.util.Objects.requireNonNull;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Post {

    private Long postId;
    private Long memberId;
    private ResidentType residentType;
    private Long zoneId;
    private String content;
    private Double latitude;
    private Double longitude;
    private PostStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static Post create(
            Long memberId,
            ResidentType residentType,
            Long zoneId,
            String content,
            Double latitude,
            Double longitude
    ) {
        validateContent(content);

        Post post = new Post();
        post.memberId = requireNonNull(memberId);
        post.zoneId = requireNonNull(zoneId);
        post.residentType = requireNonNull(residentType);
        post.content = content;
        post.latitude = requireNonNull(latitude);
        post.longitude = requireNonNull(longitude);
        post.status = PostStatus.ACTIVE;

        LocalDateTime now = LocalDateTime.now();
        post.createdAt = now;
        post.updatedAt = now;

        return post;
    }

    public boolean isActive() {
        return this.status == PostStatus.ACTIVE;
    }

    public boolean isDeleted() {
        return this.status == PostStatus.DELETED;
    }

    public boolean isWrittenBy(Long memberId) {
        return this.memberId.equals(memberId);
    }

    public boolean isInZone(Long zoneId) {
        return this.zoneId.equals(zoneId);
    }

    public boolean isWithinWriteCooldown(LocalDateTime now) {
        return this.createdAt.plusHours(24).isAfter(now);
    }

    public void update(Long requesterId, Long currentZoneId, String newContent) {
        validateActive();
        validateOwner(requesterId);
        validateSameZone(currentZoneId);
        validateContent(newContent);
        this.content = newContent;
        this.updatedAt = LocalDateTime.now();
    }

    public void delete(Long requesterId) {
        validateActive();
        validateOwner(requesterId);
        this.status = PostStatus.DELETED;
        this.updatedAt = LocalDateTime.now();
    }

    public void validateReadableIn(Long currentZoneId) {
        validateActive();
        validateSameZone(currentZoneId);
    }

    public void validateActive() {
        if (isDeleted()) {
            throw new CoreException(PostError.NOT_FOUND);
        }
    }

    private void validateOwner(Long requesterId) {
        if (!isWrittenBy(requesterId)) {
            throw new CoreException(PostError.NOT_POST_OWNER);
        }
    }

    private void validateSameZone(Long currentZoneId) {
        if (!isInZone(currentZoneId)) {
            throw new CoreException(PostError.ZONE_MISMATCH);
        }
    }

    public static void validateContent(String content) {
        if (content == null) {
            throw new CoreException(PostError.INVALID_CONTENT);
        }
        // codePointCount: 이모지가 포함된 문자열의 정확한 글자 수 카운팅 (이모지 1개 -> length는 2개로 카운팅)
        int length = content.codePointCount(0, content.length());
        if (length < 1 || length > 1000) {
            throw new CoreException(PostError.INVALID_CONTENT);
        }
    }

    public static void validateImageCount(int imageCount) {
        if (imageCount < 0 || imageCount > 5) {
            throw new CoreException(PostError.INVALID_IMAGE_COUNT);
        }
    }
}