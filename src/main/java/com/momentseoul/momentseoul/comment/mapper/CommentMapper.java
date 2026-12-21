package com.momentseoul.momentseoul.comment.mapper;

import com.momentseoul.momentseoul.comment.domain.Comment;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface CommentMapper {

    void save(Comment comment);

    Optional<Comment> findById(@Param("commentId") Long commentId);

    List<Comment> findAllByPostId(@Param("postId") Long postId);

    void updateStatus(Comment comment);

    int updateContent(Comment comment);

    int deleteAllByParentCommentId(
            @Param("parentCommentId") Long parentCommentId,
            @Param("updatedAt") LocalDateTime updatedAt
    );

    int deleteAllByPostId(
            @Param("postId") Long postId,
            @Param("updatedAt") LocalDateTime updatedAt
    );

    long countByPostId(@Param("postId") Long postId);
}