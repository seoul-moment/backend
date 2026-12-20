package com.momentseoul.momentseoul.comment.mapper;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CommentMapper {

    int deleteAllByPostId(
            @Param("postId") Long postId,
            @Param("updatedAt") LocalDateTime updatedAt
    );

    long countByPostId(@Param("postId") Long postId);
}