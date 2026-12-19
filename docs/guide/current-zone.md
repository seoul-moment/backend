# `@CurrentZone` 사용법

컨트롤러 파라미터에 `@CurrentZone`을 붙이면 요청 헤더(`X-Latitude`, `X-Longitude`)를 파싱·검증하고, 서울시 자치구 경계(`ST_Contains`)를 판정해 현재 위치의 `Zone`(`zoneId`, `zoneName`) 또는 `CurrentLocation`(`latitude`, `longitude`, `zone`)이 바로 주입됩니다.

---

## 1. 위치 인증 필수 API (기본값)

대부분의 위치 기반 API(피드, 게시글, 댓글, AI 등)에서는 `@CurrentZone Zone zone`을 사용합니다. 서울시 서비스 지역 밖이거나 경계선 위 좌표인 경우 컨트롤러 진입 전에 `403`(`Z_003`) 에러로 차단되므로 `zone`이 항상 채워집니다.

```java
@GetMapping("/api/v1/posts")
public ApiResponse<PostFeedResponse> getFeed(
        @LoginMemberId Long memberId,
        @CurrentZone Zone zone
) {
    return ApiResponse.success(postService.getFeed(memberId, zone.getZoneId()));
}
```

### 좌표(위도·경도)도 함께 필요한 경우 (`CurrentLocation`)

게시글 작성(`POST /api/v1/posts`)처럼 판정된 `Zone`과 함께 요청 좌표(`latitude`, `longitude`)도 필요한 API에서는 `@CurrentZone CurrentLocation location`을 사용합니다.

```java
@PostMapping
public ApiResponse<PostCreateResponse> createPost(
        @LoginMemberId Long memberId,
        @CurrentZone CurrentLocation location,
        @RequestBody PostCreateRequest request
) {
    Long postId = postService.createPost(
            memberId,
            location.zone().getZoneId(),
            location.latitude(),
            location.longitude(),
            request.content(),
            request.imageUrls()
    );
    return ApiResponse.success(PostCreateResponse.of(postId));
}
```

## 2. 서울 외 지역 허용 API (`required = false`)

`GET /api/v1/locations/current`처럼 서울 외 지역 요청도 에러가 아닌 정상 응답으로 처리해야 하는 API에서는 `required = false`를 지정합니다. 서울 내 좌표면 `Zone`, 서울 외 좌표(또는 경계선 위)면 `null`이 주입됩니다.

```java
@GetMapping("/api/v1/locations/current")
public ApiResponse<CurrentLocationResponse> getCurrentLocation(
        @LoginMemberId Long memberId,
        @CurrentZone(required = false) Zone zone
) {
    if (zone == null) {
        // 서울 외 지역 처리 (inServiceArea: false)
    }
    return ApiResponse.success(locationService.getCurrentLocation(memberId, zone));
}
```

## 3. 위치 헤더 자체가 선택적인 API (`headerRequired = false`)

회원가입(`POST /api/v1/members`)처럼 조건에 따라 위치 헤더 없이도 요청을 허용해야 하는 API에서는 `@CurrentZone(required = false, headerRequired = false) CurrentLocation location`을 사용합니다.

- `X-Latitude`, `X-Longitude` 헤더가 **모두 비어 있으면** `CurrentLocation.empty()`(`latitude/longitude/zone` 모두 `null`)가 주입됩니다.
- 두 헤더 중 **하나만 전달**되면 `400`(`Z_001`), **숫자/범위 오류**면 `400`(`Z_002`) 예외가 발생합니다.
- 서비스 계층에서 위치 인증이 필요한 분기에서는 `location.requireZone()`을 호출해 헤더 누락(`Z_001`)·서울 외 지역(`Z_003`)을 일관되게 검증할 수 있습니다.

```java
@PostMapping
public ApiResponse<MemberSignUpResponse> signUp(
        @CurrentZone(required = false, headerRequired = false) CurrentLocation location,
        @RequestBody MemberSignUpRequest request
) {
    Long memberId = memberService.signUp(..., location);
    return ApiResponse.success(MemberSignUpResponse.of(memberId));
}
```

## 4. 실패 시 예외 응답

| 상황 | HTTP 상태 | 에러 코드 |
| :--- | :--- | :--- |
| `X-Latitude` 또는 `X-Longitude` 헤더 누락·공백 (`headerRequired = true` 또는 한쪽만 전달) | `400 Bad Request` | `Z_001` (`MISSING_LOCATION_HEADER`) |
| 숫자 형식 오류, `NaN`/`Infinity`, 위도(`-90~90`)·경도(`-180~180`) 범위 초과 | `400 Bad Request` | `Z_002` (`INVALID_COORDINATE`) |
| 서울 외 지역 또는 자치구 경계선 위 (`required = true` 또는 `requireZone()` 호출 시) | `403 Forbidden` | `Z_003` (`OUT_OF_SERVICE_AREA`) |

---

## 주의사항

- `required = false`여도 `headerRequired = true`(기본값)이면 위치 헤더 누락(`Z_001`)과 좌표 형식·범위 오류(`Z_002`)는 동일하게 `400` 예외가 발생합니다.
- `@CurrentZone`은 `Zone` 또는 `CurrentLocation` 타입 파라미터에 동작합니다.
- Swagger `ControllerDoc`에서는 메서드 레벨 `@Parameters`로 `X-Latitude`, `X-Longitude` 헤더를 명시하고, `Zone` / `CurrentLocation` 파라미터에는 `@Parameter(hidden = true)`를 붙여 문서에서 숨깁니다 ([`docs/swagger.md`](../swagger.md) 참고).
