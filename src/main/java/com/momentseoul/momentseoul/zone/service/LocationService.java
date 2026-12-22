package com.momentseoul.momentseoul.zone.service;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.zone.controller.dto.response.CurrentLocationResponse;
import com.momentseoul.momentseoul.zone.domain.Zone;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class LocationService {

    private final MemberMapper memberMapper;

    // ===================== 현재 위치 정보 조회 =====================

    /**
     * 현재 위치의 서비스 지역 여부, Zone 정보, 로그인 회원의 주민/방문객 구분을 조회한다.
     * 서울 밖(zone == null)이면 에러가 아닌 inServiceArea false로 응답하고,
     * 비로그인(memberId == null)이면 residentType을 null로 응답한다.
     */
    public CurrentLocationResponse getCurrentLocation(Long memberId, Zone zone) {
        // 1. 서울 밖 또는 경계선 위 좌표 → 서비스 지역 밖 (residentType null)
        if (zone == null) {
            return CurrentLocationResponse.outOfServiceArea();
        }

        // 2. 비로그인 → Zone 정보만 반환 (residentType null)
        if (memberId == null) {
            return CurrentLocationResponse.inServiceArea(zone, null);
        }

        // 3. 로그인 → 등록 동네와 현재 Zone을 비교해 주민/방문객 판정
        return CurrentLocationResponse.inServiceArea(zone, determineResidentType(memberId, zone.getZoneId()));
    }

    // ===================== 내부 헬퍼 =====================

    private ResidentType determineResidentType(Long memberId, Long currentZoneId) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();
        return member.determineResidentType(currentZoneId);
    }
}
