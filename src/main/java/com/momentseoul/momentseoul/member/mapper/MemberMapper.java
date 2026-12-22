package com.momentseoul.momentseoul.member.mapper;

import com.momentseoul.momentseoul.member.domain.Member;
import java.util.Optional;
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

    Optional<Member> findById(@Param("memberId") Long memberId);

    Optional<Member> findByEmail(@Param("email") String email);

    void save(Member member);

    void updateNickname(Member member);

    int updatePassword(Member member);

    int updateProfileImage(Member member);

    int updateZone(Member member);

    int updateWithdrawal(Member member);
}