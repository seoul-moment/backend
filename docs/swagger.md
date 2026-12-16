# Swagger(OpenAPI) 문서화 가이드

API 문서는 **전역 설정(`SwaggerConfig`)** 과 **컨트롤러별 문서 인터페이스(`{Domain}ControllerDoc`)** 두 곳으로 나눠 관리한다.
컨트롤러에는 매핑·비즈니스 코드만 두고, Swagger 어노테이션은 모두 Doc 인터페이스에 모은다.

- Swagger UI: 로컬 `http://localhost:8080/swagger-ui.html`, 운영 `https://api.momentseoul.site/swagger-ui.html` (dev·prod 모두 활성, 인증 없이 접근 가능)
- API 명세(JSON): `/v3/api-docs`

---

## 1. 전역 설정: `global/config/SwaggerConfig`

| 메서드 | 역할 |
| --- | --- |
| `createApiInfo()` | API 제목, 설명, 버전 |
| `createJWTSecurityScheme()` | JWT Bearer 인증 스키마(`JWT`) |
| `createServers()` | 로컬(`http://localhost:8080`), 운영(`https://api.momentseoul.site`) |
| `createTags()` | 도메인별 태그 그룹 (Authentication, Members, Locations, Posts, Comments, Likes, AI, Images) |

- **JWT는 전역 적용**한다. Swagger UI에서 **Authorize**에 Access Token(`Bearer` 제외)을 한 번 입력하면 모든 요청에 자동으로 붙는다.
- 새 도메인 태그가 필요하면 `createTags()`에 먼저 추가하고, Doc 인터페이스의 `@Tag(name = ...)`과 이름을 맞춘다.

## 2. ControllerDoc 작성 규칙

- **위치:** `global/swagger/{domain}/{Domain}ControllerDoc.java` (예: `global/swagger/post/PostControllerDoc.java`)
- **역할 분리:**
  - Controller에는 `@RestController`, `@GetMapping` 같은 매핑 어노테이션과 `@Valid`, `@RequestBody`, `@PathVariable`, `@LoginMemberId` 등 바인딩 어노테이션을 둔다.
  - Doc 인터페이스에는 `@Tag`, `@Operation`, `@ApiResponses`, `@Parameter` 같은 문서 어노테이션만 둔다.
  - Controller는 Doc을 `implements`하고, 메서드 시그니처를 Doc과 일치시킨다.
- **응답 스키마:**
  - 성공 응답(`200`)은 `@ApiResponse(responseCode = "200", description = "...")`에서 `content`를 생략해 springdoc이 반환 타입(`ApiResponse<T>`)에서 스키마를 자동 추론하게 한다.
  - 실패 응답(`400`, `401`, `403`, `404`, `500` 등)은 `@ApiResponse`에 `@ExampleObject`를 수동 작성하지 않고 **`@ApiErrorCodes`**에 발생 가능한 `ErrorCode` Enum을 선언한다 (`ApiErrorCodeOperationCustomizer`가 HTTP 상태코드별 그룹핑과 `ApiResponse.error(...)` JSON 예시를 자동 생성한다).
  - 새 도메인 `ErrorCode` Enum이 추가되면 `global/swagger/ApiErrorCodes`에 해당 Enum 배열 속성(예: `AiError[] ai() default {};`)을 한 줄 추가한다 (`OperationCustomizer` 수정 불필요).
- **이름 충돌:** Swagger의 `@ApiResponse` 어노테이션과 우리 `global.response.ApiResponse` 클래스는 이름이 같다.
  Doc 인터페이스에서는 Swagger 어노테이션을 import하고, 반환 타입의 `ApiResponse`는 FQCN으로 적는다.
- **인증이 필요 없는 공개 API:** `@SecurityRequirements()`(빈 값)를 붙여 전역 JWT 요구사항을 해제한다.
  대상은 `SecurityConfig`의 permitAll 경로와 같다: 회원가입, 로그인, 토큰 재발급, 이메일/닉네임 중복 확인, 현재 위치 조회(선택적 인증).
  permitAll 경로를 추가하면 Doc에도 함께 반영한다.
- **위치 헤더(`X-Latitude`, `X-Longitude`):** 공통 ArgumentResolver에서 처리하므로 메서드 파라미터가 아니다.
  위치가 필요한 API에만 메서드 레벨 `@Parameters`로 `in = ParameterIn.HEADER`를 명시한다.

## 3. 예시

```java
// global/swagger/post/PostControllerDoc.java
@Tag(name = "Posts", description = "📰 게시글 API - 피드 목록, 게시글 조회·작성·수정·삭제 API")
public interface PostControllerDoc {

    @Operation(summary = "게시글 상세 조회", description = "현재 위치 Zone에 속한 게시글의 상세 정보를 조회합니다.")
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "게시글 상세 조회 성공")
    @ApiErrorCodes(
            post = {PostError.ZONE_MISMATCH, PostError.NOT_FOUND},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostDetailResponse> getPost(
            @Parameter(hidden = true) Long memberId,
            @Parameter(description = "조회할 게시글 ID", example = "1", required = true) Long postId
    );
}

// global/swagger/member/MemberControllerDoc.java: 공개 API
@Operation(summary = "이메일 중복 확인")
@SecurityRequirements
@ApiResponses({
        @ApiResponse(responseCode = "200", description = "중복 확인 성공")
})
com.momentseoul.momentseoul.global.response.ApiResponse<EmailCheckResponse> checkEmail(@Parameter(description = "확인할 이메일") String email);
```

```java
// post/controller/PostController.java
@RestController
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
public class PostController implements PostControllerDoc {

    private final PostService postService;

    @GetMapping("/{postId}")
    public ApiResponse<PostDetailResponse> getPost(@LoginMemberId Long memberId, @PathVariable Long postId) {
        return ApiResponse.success(postService.getPost(memberId, postId));
    }
}
```

> `@LoginMemberId`처럼 클라이언트가 직접 보내지 않는 파라미터는 Doc에서 `@Parameter(hidden = true)`로 숨긴다.
