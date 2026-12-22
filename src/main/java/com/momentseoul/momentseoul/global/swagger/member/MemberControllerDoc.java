package com.momentseoul.momentseoul.global.swagger.member;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberSignUpRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberWithdrawRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.NicknameChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.PasswordChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.ProfileImageUpdateRequest;
import com.momentseoul.momentseoul.member.controller.dto.response.DuplicateCheckResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberProfileResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberSignUpResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.ProfileImageUpdateResponse;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.oauth2.jwt.Jwt;

@Tag(name = "Members", description = "👤 회원 API - 회원가입, 중복 확인, 내 정보 조회·수정, 탈퇴 API")
public interface MemberControllerDoc {

    @Operation(
            summary = "회원가입",
            description = "이메일, 닉네임, 비밀번호, 생년월일, 성별, 등록 동네를 검증해 회원을 생성합니다. "
                    + "등록 동네(zoneId)를 선택한 경우 X-Latitude·X-Longitude 헤더의 좌표로 Zone을 재판정해 일치 여부를 검증하며, "
                    + "서울 비거주(zoneId: null)는 위치 헤더 없이도 가입할 수 있습니다."
    )
    @SecurityRequirements
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = false,
                    description = "현재 위치 위도 (등록 동네 선택 시 필수)", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = false,
                    description = "현재 위치 경도 (등록 동네 선택 시 필수)", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "회원가입 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.INVALID_EMAIL,
                    MemberError.DUPLICATE_EMAIL,
                    MemberError.INVALID_NICKNAME,
                    MemberError.DUPLICATE_NICKNAME,
                    MemberError.INVALID_PASSWORD,
                    MemberError.INVALID_MEMBER_INFO
            },
            zone = {
                    ZoneError.MISSING_LOCATION_HEADER,
                    ZoneError.INVALID_COORDINATE,
                    ZoneError.OUT_OF_SERVICE_AREA
            },
            common = {CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<MemberSignUpResponse> signUp(
            @Parameter(hidden = true) CurrentLocation location,
            MemberSignUpRequest request
    );

    @Operation(
            summary = "이메일 중복 확인",
            description = "이메일 형식을 검증하고 사용 가능 여부를 반환합니다. 이미 사용 중인 경우에도 200 OK와 available: false를 반환합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "이메일 중복 확인 성공")
    @ApiErrorCodes(
            member = {MemberError.INVALID_EMAIL},
            common = {CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<DuplicateCheckResponse> checkEmail(
            @Parameter(description = "확인할 이메일", example = "user@example.com", required = true)
            String email
    );

    @Operation(
            summary = "닉네임 중복 확인",
            description = "닉네임 형식(2~10자, 공백 불가)을 검증하고 사용 가능 여부를 반환합니다. 로그인 상태에서 본인 현재 닉네임을 조회하면 available: true를 반환합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "닉네임 중복 확인 성공")
    @ApiErrorCodes(
            member = {MemberError.INVALID_NICKNAME},
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<DuplicateCheckResponse> checkNickname(
            @Parameter(hidden = true)
            Long memberId,
            @Parameter(description = "확인할 닉네임 (2~10자, 공백 불가)", example = "모먼트서울", required = true)
            String nickname
    );

    @Operation(
            summary = "내 정보 조회",
            description = "로그인한 회원의 기본 정보(이메일, 닉네임, 프로필 이미지, 생년월일, 성별, 등록 동네)를 조회합니다. "
                    + "서울 비거주 회원은 zone이 null로 반환됩니다."
    )
    @ApiResponse(responseCode = "200", description = "내 정보 조회 성공")
    @ApiErrorCodes(
            member = {MemberError.NOT_FOUND, MemberError.INACTIVE_MEMBER},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<MemberProfileResponse> getMyProfile(
            @Parameter(hidden = true) Long memberId
    );

    @Operation(
            summary = "닉네임 변경",
            description = "로그인한 회원의 닉네임을 변경합니다. 공백 없이 2~10자여야 하며, 다른 회원이 이미 사용 중인 닉네임으로는 변경할 수 없습니다."
    )
    @ApiResponse(responseCode = "200", description = "닉네임 변경 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.INVALID_NICKNAME,
                    MemberError.DUPLICATE_NICKNAME,
                    MemberError.NOT_FOUND,
                    MemberError.INACTIVE_MEMBER
            },
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> changeNickname(
            @Parameter(hidden = true) Long memberId,
            NicknameChangeRequest request
    );

    @Operation(
            summary = "비밀번호 변경",
            description = "현재 비밀번호를 확인한 뒤 새 비밀번호(최소 8자 이상, 현재 비밀번호와 달라야 함)로 변경합니다. "
                    + "변경 완료 시 Redis의 Refresh Token을 삭제하고 사용 중인 Access Token을 남은 만료 시간만큼 블랙리스트에 등록하여 재로그인하도록 합니다."
    )
    @ApiResponse(responseCode = "200", description = "비밀번호 변경 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.INVALID_PASSWORD,
                    MemberError.SAME_AS_CURRENT_PASSWORD,
                    MemberError.PASSWORD_MISMATCH,
                    MemberError.NOT_FOUND,
                    MemberError.INACTIVE_MEMBER
            },
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> changePassword(
            @Parameter(hidden = true) Jwt jwt,
            PasswordChangeRequest request
    );

    @Operation(
            summary = "프로필 이미지 변경",
            description = "업로드된 서비스 이미지 저장소 URL로 프로필 이미지를 변경합니다. "
                    + "profileImageUrl에 null을 전달하면 기본 프로필 이미지로 복귀하며, "
                    + "서비스 이미지 저장소 주소가 아닌 외부 URL이나 잘못된 형식의 URL은 차단됩니다."
    )
    @ApiResponse(responseCode = "200", description = "프로필 이미지 변경 성공")
    @ApiErrorCodes(
            image = {ImageError.INVALID_IMAGE_URL},
            member = {MemberError.NOT_FOUND, MemberError.INACTIVE_MEMBER},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<ProfileImageUpdateResponse> updateProfileImage(
            @Parameter(hidden = true) Long memberId,
            ProfileImageUpdateRequest request
    );

    @Operation(
            summary = "등록 동네 변경",
            description = "요청 본문 없이 X-Latitude·X-Longitude 헤더의 현재 좌표로 판정된 Zone으로 로그인한 회원의 등록 동네를 변경합니다. "
                    + "현재 위치가 서울 서비스 지역 밖(자치구 경계선 위 포함)이면 변경할 수 없으며, "
                    + "이미 등록된 동네와 같은 Zone으로 요청하면 M_012 에러를 반환합니다. "
                    + "등록 동네를 변경하면 30일 동안 다시 변경(서울 비거주로 변경 포함)할 수 없으며, "
                    + "제한 중 요청하면 429 상태와 함께 error.data.availableAt에 변경 가능 일시를 반환합니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "등록 동네 변경 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.SAME_AS_CURRENT_ZONE,
                    MemberError.ZONE_CHANGE_COOLDOWN,
                    MemberError.NOT_FOUND,
                    MemberError.INACTIVE_MEMBER
            },
            zone = {
                    ZoneError.MISSING_LOCATION_HEADER,
                    ZoneError.INVALID_COORDINATE,
                    ZoneError.OUT_OF_SERVICE_AREA
            },
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> changeZone(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone
    );

    @Operation(
            summary = "서울 비거주로 변경",
            description = "로그인한 회원의 등록 동네를 서울 비거주(zone: null)로 변경합니다. 위치 헤더 없이 서울 밖에서도 요청할 수 있습니다. "
                    + "이미 서울 비거주인 회원이 요청하면 M_013 에러를 반환합니다. "
                    + "등록 동네 변경과 같은 30일 변경 제한이 적용되며, 제한 중 요청하면 429 상태와 함께 error.data.availableAt에 변경 가능 일시를 반환합니다."
    )
    @ApiResponse(responseCode = "200", description = "서울 비거주로 변경 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.ALREADY_NON_RESIDENT,
                    MemberError.ZONE_CHANGE_COOLDOWN,
                    MemberError.NOT_FOUND,
                    MemberError.INACTIVE_MEMBER
            },
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> clearZone(
            @Parameter(hidden = true) Long memberId
    );

    @Operation(
            summary = "회원 탈퇴",
            description = "현재 비밀번호를 재확인한 뒤 회원을 소프트 삭제(INACTIVE)하고 이메일·닉네임을 withdrawn_{memberId} 형태로 익명화합니다. "
                    + "회원이 누른 좋아요를 모두 삭제하며(작성한 게시글·댓글은 유지), Refresh Token 삭제 및 Access Token 블랙리스트 등록으로 즉시 토큰을 무효화합니다."
    )
    @ApiResponse(responseCode = "200", description = "회원 탈퇴 성공")
    @ApiErrorCodes(
            member = {
                    MemberError.PASSWORD_MISMATCH,
                    MemberError.NOT_FOUND,
                    MemberError.INACTIVE_MEMBER
            },
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> withdraw(
            @Parameter(hidden = true) Jwt jwt,
            MemberWithdrawRequest request
    );
}
