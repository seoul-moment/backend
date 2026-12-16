package com.momentseoul.momentseoul.postlike.mapper;

import com.momentseoul.momentseoul.postlike.domain.PostLike;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PostLikeMapper {

    void save(PostLike postLike);

    int deleteByPostIdAndMemberId(
            @Param("postId") Long postId,
            @Param("memberId") Long memberId
    );

    boolean existsByPostIdAndMemberId(
            @Param("postId") Long postId,
            @Param("memberId") Long memberId
    );

    long countByPostId(@Param("postId") Long postId);

    int deleteAllByMemberId(@Param("memberId") Long memberId);
}
