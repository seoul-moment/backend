# 백엔드 코드 컨벤션

Moment Seoul 백엔드의 계층별 코드 작성 규칙을 정리한다. 새로운 규칙이 합의되면 해당 계층 섹션에 추가한다.

---

## 1. 패키지 구조

기능(도메인) 단위로 패키지를 구성하고, 전역 공통 코드는 `global` 아래에 둔다.

```text
com.momentseoul.momentseoul
├── global
│   ├── error        # ErrorCode, ErrorMessage, CoreException, CommonError, ApiControllerAdvice
│   └── response     # ApiResponse, ResultType
└── {domain}         # 예: member, zone, post, comment
    ├── domain       # 도메인 모델, Enum
    ├── exception    # 도메인 전용 ErrorCode Enum (예: MemberError)
    ├── mapper       # MyBatis Mapper (확장 예정)
    ├── service      # 비즈니스 서비스 (확장 예정)
    └── controller   # REST 컨트롤러, 요청/응답 DTO (확장 예정)
```

---

## 2. 공통 응답 및 예외 처리

- 모든 API 응답은 `ApiResponse<T>` (`{ result, data, error }`)로 반환한다.
  - 성공: `ApiResponse.success()`, `ApiResponse.success(data)` (`result: "SUCCESS"`)
  - 실패: `ApiResponse.error(errorCode)`, `ApiResponse.error(errorCode, errorData)` (`result: "ERROR"`)
- 비즈니스 예외는 `CoreException`을 던지며, 도메인별 에러 코드는 `ErrorCode` 인터페이스를 구현하는 `{Domain}Error` Enum으로 정의한다.
- 도메인 상태/용어와 에러 코드 네이밍을 일관성 있게 맞춘다 (예: `MemberStatus.INACTIVE` ↔ `MemberError.INACTIVE_MEMBER`).
- **`401 Unauthorized`는 토큰 인증 실패(Access Token 누락·만료·위조·블랙리스트, Refresh Token 만료·불일치)에만 사용한다.**
  - 프론트엔드는 일반 API의 401을 받으면 토큰 재발급(`POST /api/v1/auth/reissue`)을 시도하고, 재발급 API의 401을 받으면 로그인 화면으로 이동한다.
  - 로그인 실패(`MemberError.INVALID_CREDENTIALS`)를 포함한 요청 내용 오류는 401이 아닌 `400 Bad Request`로 응답해 재발급 흐름과 섞이지 않게 한다.

---

## 3. Domain 규칙

- **생성 방식 (`@Builder` 사용 금지):**
  - `@Builder`를 사용하지 않는다.
  - 정적 팩토리 메서드(예: `create(...)`)에서 `new Entity()`로 인스턴스를 만든 뒤 필드를 직접 대입해 반환한다.
  - 요청용 중간 Wrapper DTO 대신 필요한 파라미터를 직접 전달한다.
- **Lombok & MyBatis 매핑:**
  - `@Getter`와 `@NoArgsConstructor(access = AccessLevel.PROTECTED)`를 사용한다 (MyBatis 자동 매핑 지원 및 외부 `new` 차단).
  - 무분별한 `@Setter`를 열지 않고 의미 있는 도메인 메서드로만 상태를 변경한다.
- **상수 처리:**
  - 단순 길이, 정규식, 기본 경로, 표시 문구 등은 `static final` 상수로 분리하지 않고 메서드 내부에 인라인으로 작성한다.
- **메서드 배치 순서:**
  - 클래스 상단에 **생성·조회·상태 변경 기능 메서드**를 두고, **validation 메서드**는 클래스 하단에 모아 둔다.
  - 중복되는 검증 로직은 하단 validation 메서드로 분리해 재사용한다.
- **도메인 순수성:**
  - 도메인 모델에 `PasswordEncoder` 같은 외부 인프라·서비스 의존성을 주입하지 않는다.
  - 비밀번호 해싱·일치 검증 등은 서비스 계층에서 처리하고, 도메인에는 처리된 값을 전달한다.

```java
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    private Long memberId;
    private String email;
    private String nickname;
    private String password;
    // ...

    public static Member create(String email, String nickname, String password, ...) {
        validateEmail(email);
        validateNickname(nickname);
        validateEncodedPassword(password);

        Member member = new Member();
        member.email = email;
        member.nickname = nickname;
        member.password = password;
        return member;
    }

    public void changeNickname(String newNickname) {
        validateActive();
        validateNickname(newNickname);
        this.nickname = newNickname;
        this.updatedAt = LocalDateTime.now();
    }

    // --- validation 메서드는 하단에 배치 ---
    public static void validateEmail(String email) {
        if (email == null || !email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new CoreException(MemberError.INVALID_EMAIL);
        }
    }
}
```

---

## 4. Mapper 규칙

- `SELECT *`를 금지하고 필요한 스칼라 컬럼만 명시적으로 조회한다.
- `SRID 4326` 공간 좌표 생성 시 반드시 `'axis-order=long-lat'` 옵션을 명시한다.
- 소프트 삭제 도메인(`post`, `comment`) 조회 시 `status = 'ACTIVE'` 조건을 누락하지 않는다.
- *(상세 매퍼·XML 작성 규칙은 구현 시점에 추가)*

---

## 5. Service 규칙

- *(확정 시 추가)*

---

## 6. Controller 규칙

- Base URL은 `/api/v1`, JSON 필드는 camelCase, 일시는 ISO-8601 KST(`+09:00`) 형식을 사용한다.
- Swagger 문서 어노테이션은 컨트롤러에 직접 달지 않고 `global/swagger/{domain}/{Domain}ControllerDoc` 인터페이스에 작성한 뒤 컨트롤러가 `implements`한다. 상세 규칙은 [`docs/swagger.md`](./swagger.md)를 따른다.
- *(요청/응답 DTO, 검증 등 상세 규칙은 확정 시 추가)*

---

## 7. Test 규칙

상세 실행 및 검증 절차는 [`.agents/skills/test/SKILL.md`](../.agents/skills/test/SKILL.md)를 따른다.

- **계층별 테스트 어노테이션:** 통합 테스트는 `@SpringBootTest`를 직접 조합하지 않고 `support` 패키지의 계층별 메타 어노테이션을 사용한다.

  | 계층 | 어노테이션 | 구성 |
  | :--- | :--- | :--- |
  | Domain | 없음 (순수 JUnit) | Spring 컨텍스트 없이 도메인 규칙만 단위 테스트 |
  | Mapper / Redis Repository | `@RepositoryTest` | `@SpringBootTest` + Testcontainers(MySQL, Redis) |
  | Service | `@ServiceTest` | `@RepositoryTest` 구성 + `FixedClockTestConfiguration`(고정 `Clock`) |
  | Controller / Security | `@ApiTest` | `@RepositoryTest` 구성 + `@AutoConfigureMockMvc` |

- **생성자 주입:** 계층별 어노테이션은 `@TestConstructor(autowireMode = ALL)`를 포함하므로 `@Autowired` 필드 대신 `private final` 필드 + `@RequiredArgsConstructor`로 주입받는다.
- **1테스트 1행위:** 하나의 테스트 메서드는 하나의 정상 또는 실패 시나리오만 검증한다 (여러 메서드의 실패 케이스를 한 테스트에 묶지 않는다).
- **격리:** 테스트 클래스·메서드에 `@Transactional`을 붙이지 않는다. 계층별 어노테이션에 포함된 `TestDataCleanupListener`가 테스트 메서드마다 전체 테이블 truncate와 Redis `flushAll`을 자동 수행하므로 `@AfterEach`에서 데이터를 수동 정리하지 않는다.
- **네이밍 & 구조:** `{ClassName}Test.java`, `@DisplayName`은 상황과 기대 결과를 담은 완전한 한국어 문장, 메서드명은 영어, `// given` · `// when` · `// then` 주석을 명시한다.
- **예외 검증:** `CoreException` 타입과 함께 `ErrorCode`를 반드시 검증한다.
