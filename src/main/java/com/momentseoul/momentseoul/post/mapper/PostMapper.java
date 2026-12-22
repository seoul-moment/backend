package com.momentseoul.momentseoul.post.mapper;

import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.domain.PostImage;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PostMapper {

    void save(Post post);

    void saveImages(@Param("images") List<PostImage> images);

    Optional<LocalDateTime> findLatestActiveCreatedAt(
            @Param("memberId") Long memberId,
            @Param("zoneId") Long zoneId
    );

    Optional<Post> findById(@Param("postId") Long postId);

    List<String> findImageUrlsByPostId(@Param("postId") Long postId);

    List<Post> findFeed(
            @Param("zoneId") Long zoneId,
            @Param("cursor") Long cursor,
            @Param("limit") int limit
    );

    List<Post> findAllByMemberIdAndZoneId(
            @Param("memberId") Long memberId,
            @Param("zoneId") Long zoneId,
            @Param("cursor") Long cursor,
            @Param("limit") int limit
    );

    int updateStatus(Post post);

    int updateContent(Post post);

    void deleteImagesByPostId(@Param("postId") Long postId);
}