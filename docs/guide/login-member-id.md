# `@LoginMemberId` 사용법

컨트롤러 파라미터에 `@LoginMemberId`를 붙이면 JWT의 `sub` 클레임에서 추출한 로그인 회원의 `memberId`(`Long`)가 바로 주입됩니다.

---

## 1. 인증 필수 API

보호 경로에서는 미인증 요청이 필터에서 401로 차단되므로 `memberId`가 항상 채워집니다.

```java
@GetMapping("/api/v1/members/me")
public ApiResponse<MemberProfileResponse> getMyProfile(@LoginMemberId Long memberId) {
    return ApiResponse.success(memberService.getProfile(memberId));
}
```

## 2. 비로그인 허용 API (선택적 인증)

`GET /api/v1/locations/current`, `GET /api/v1/members/check-nickname`처럼 비로그인 호출도 허용하는 API에서는 비로그인 시 `null`, 로그인 시 `memberId`가 주입됩니다.

```java
@GetMapping("/api/v1/locations/current")
public ApiResponse<CurrentLocationResponse> getCurrentLocation(@LoginMemberId Long memberId) {
    if (memberId == null) {
        // 비로그인 처리
    }
    return ApiResponse.success(locationService.getCurrentLocation(memberId));
}
```

## 3. 토큰 메타데이터(`jti`, 만료 시각)가 필요할 때

로그아웃·비밀번호 변경·회원 탈퇴처럼 Access Token을 블랙리스트에 등록해야 하는 API에서는 `@AuthenticationPrincipal Jwt`를 직접 주입받습니다.

```java
@PostMapping("/api/v1/auth/logout")
public ApiResponse<Void> logout(@AuthenticationPrincipal Jwt jwt) {
    Long memberId = jwtTokenProvider.extractMemberId(jwt);
    String jti = jwt.getId();
    Duration remaining = jwtTokenProvider.getRemainingValidity(jwt);
    ...
}
```

---

## 주의사항

- 비로그인 허용 API에서는 `null`이 들어올 수 있으므로 원시 타입 `long` 대신 반드시 **`Long`**을 사용합니다.
- 로그인·회원가입·토큰 재발급·이메일 중복 확인·헬스체크 경로는 토큰을 해석하지 않으므로 `@LoginMemberId`를 붙여도 항상 `null`입니다.
