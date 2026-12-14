---
name: test
description: >-
  기능 구현이나 버그 수정에 대한 단위 테스트 및 Testcontainers 기반 통합 테스트를 작성·실행할 때 사용한다.
  테스트 격리, 네이밍, Given-When-Then 구조, 상태·예외 검증 규칙을 준수해 테스트 코드를 작성할 때 활성화한다.
---

# Test (테스트 작성 및 검증 규칙)

실제 운영 환경과 가까운 조건에서 동작을 신뢰성 있게 검증할 수 있도록 단위 테스트와 Testcontainers 기반 통합 테스트를 일관된 형식으로 작성한다.

## 1. 테스트 전략

- **단위 테스트:** 도메인 규칙, 유효성 검증, 유틸리티 등 외부 인프라 없이 빠르게 검증할 수 있는 핵심 로직은 단위 테스트로 작성한다.
- **통합 테스트 (Testcontainers):** DB(MySQL 8 공간 쿼리·MyBatis 매퍼), Redis(토큰·블랙리스트·캐시·카운터) 등 인프라 연동이 필요한 기능은 **Testcontainers**로 실제 컨테이너를 띄워 검증한다.
- **계층별 테스트 어노테이션 (`support` 패키지):** 통합 테스트는 `@SpringBootTest`를 직접 조합하지 않고 계층에 맞는 메타 어노테이션 하나만 붙인다.

  | 테스트 대상 | 어노테이션 | 포함 구성 |
  | :--- | :--- | :--- |
  | Domain (도메인 모델·검증) | 없음 (순수 JUnit) | Spring 컨텍스트 없음 |
  | MyBatis Mapper, Redis Repository | `@RepositoryTest` | `@SpringBootTest`, Testcontainers(MySQL·Redis) |
  | Service, 비즈니스 컴포넌트 | `@ServiceTest` | 위 구성 + `FixedClockTestConfiguration`(고정 `Clock`) |
  | Controller, Security 필터 | `@ApiTest` | 위 구성(고정 Clock 제외) + `@AutoConfigureMockMvc` |

  - 공통으로 `@TestConstructor(autowireMode = ALL)`와 `TestDataCleanupListener`(`MERGE_WITH_DEFAULTS`)를 포함한다.
  - 테스트 전용 설정(`@Import(TestController.class)`, `@AutoConfigureMetrics`, `@Sql` 스키마 등)이 필요하면 계층 어노테이션과 함께 테스트 클래스에 추가한다.
- **생성자 주입:** `@Autowired` 필드 대신 `private final` 필드와 `@RequiredArgsConstructor`로 빈을 주입받는다.

```java
@RepositoryTest
@RequiredArgsConstructor
class ZoneMapperTest {

    private final ZoneMapper zoneMapper;
    private final JdbcTemplate jdbcTemplate;
}
```

- **`@Transactional` 사용 금지:** 테스트 클래스와 메서드에 `@Transactional`을 붙이지 않는다.
  - 테스트 롤백에 의존하면 실제 커밋·트랜잭션 경계·지연 동작을 놓칠 수 있다.
  - 테스트 데이터 격리는 `TestDataCleanupListener`가 담당한다. 테스트 클래스 시작 전과 각 테스트 메서드 종료 후 전체 테이블을 truncate하고, 메서드 종료 후 Redis를 `flushAll`하므로 `@AfterEach`에서 데이터를 수동으로 정리하지 않는다.

## 2. 네이밍 및 구조 규칙

- **파일명:** `{ClassName}Test.java` 형식을 따른다 (예: `PostServiceTest.java`, `ZoneMapperTest.java`).
- **`@DisplayName`과 메서드명:**
  - `@DisplayName`은 **상황과 기대 결과를 담은 완전한 한국어 문장**으로 작성한다.
  - 테스트 메서드명은 영어로 작성한다.
- **Given-When-Then 주석:**
  - 모든 테스트 메서드에 `// given`, `// when`, `// then` 주석을 명시한다.
  - 예외 검증처럼 실행과 검증이 결합된 경우 `// when & then`으로 합쳐서 작성할 수 있다.

```java
@Test
@DisplayName("같은 구역에 24시간 내 게시글을 다시 작성하면 예외가 발생한다.")
void createPost_within24HoursInSameZone_throwsException() {
    // given
    ...

    // when & then
    assertThatThrownBy(() -> postService.create(...))
            .isInstanceOf(CoreException.class)
            .extracting(e -> ((CoreException) e).getErrorCode())
            .isEqualTo(PostError.DUPLICATE_WITHIN_24_HOURS);
}
```

## 3. 검증 원칙

- **1테스트 1행위:** 하나의 테스트 메서드는 하나의 정상 또는 실패 시나리오만 검증한다. 여러 메서드의 예외나 서로 다른 조건을 한 테스트에 묶지 않는다.
- **상태 변경 재조회 검증:** 생성·수정·삭제·토큰 저장/무효화 등 상태 변경 테스트는 메서드 반환값만 확인하지 않고 **DB나 Redis에서 직접 다시 조회해** 실제 반영 여부를 검증한다.
- **예외 검증:** 예외가 발생하는 테스트는 예외 타입만 확인하지 않고 **메시지 또는 `ErrorCode`를 함께 검증**한다.
- **경계값·실패 경로 포함:** 정상 흐름뿐 아니라 권한 없음, Zone 불일치, 소프트 삭제(`DELETED`) 제외, 중복 요청 등 도메인 규칙의 실패 경로를 함께 검증한다.

## 4. 완료 체크리스트

- [ ] 통합 테스트에 계층에 맞는 어노테이션(`@RepositoryTest` / `@ServiceTest` / `@ApiTest`)을 사용하고 생성자 주입으로 빈을 받았는가?
- [ ] 테스트 클래스·메서드에 `@Transactional`이 붙어 있지 않고, `@AfterEach` 수동 데이터 정리 코드가 없는가?
- [ ] 파일명이 `{ClassName}Test.java`이고, `@DisplayName`(완전한 한국어 문장)과 영어 메서드명 규칙을 지켰는가?
- [ ] 모든 테스트에 `// given`, `// when`, `// then` (또는 `// when & then`) 주석이 들어 있는가?
- [ ] 상태 변경 결과를 DB/Redis에서 다시 조회해 검증했는가?
- [ ] 예외 테스트가 타입과 메시지 또는 `ErrorCode`를 함께 검증하는가?
- [ ] `./gradlew test`로 작성한 테스트와 기존 테스트가 모두 통과하는가?
