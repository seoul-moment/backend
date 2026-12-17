package com.momentseoul.momentseoul.member.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberMapper {

    boolean existsByEmail(@Param("email") String email);

    boolean existsByNickname(@Param("nickname") String nickname);

    boolean existsByNicknameAndMemberIdNot(
            @Param("nickname") String nickname,
            @Param("memberId") Long memberId
    );
}
