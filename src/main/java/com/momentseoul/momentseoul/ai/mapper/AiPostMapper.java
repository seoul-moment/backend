package com.momentseoul.momentseoul.ai.mapper;

import com.momentseoul.momentseoul.ai.domain.Coordinate;
import com.momentseoul.momentseoul.post.domain.Post;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface AiPostMapper {

    /**
     * Zone의 최근 ACTIVE 게시글을 최신순으로 조회한다.
     * centers가 비어 있지 않으면 그중 한 좌표라도 반경 안에 있는 게시글만 조회한다.
     */
    List<Post> findRecentPosts(
            @Param("zoneId") Long zoneId,
            @Param("since") LocalDateTime since,
            @Param("centers") List<Coordinate> centers,
            @Param("radiusMeters") int radiusMeters,
            @Param("limit") int limit
    );
}