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
- **`@Transactional` 사용 금지:** 테스트 클래스와 메서드에 `@Transactional`을 붙이지 않는다.
  - 테스트 롤백에 의존하면 실제 커밋·트랜잭션 경계·지연 동작을 놓칠 수 있으므로, 테스트 데이터 격리는 `@BeforeEach` / `@AfterEach` 등에서 명시적으로 정리한다.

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

- [ ] 테스트 클래스·메서드에 `@Transactional`이 붙어 있지 않은가?
- [ ] 파일명이 `{ClassName}Test.java`이고, `@DisplayName`(완전한 한국어 문장)과 영어 메서드명 규칙을 지켰는가?
- [ ] 모든 테스트에 `// given`, `// when`, `// then` (또는 `// when & then`) 주석이 들어 있는가?
- [ ] 상태 변경 결과를 DB/Redis에서 다시 조회해 검증했는가?
- [ ] 예외 테스트가 타입과 메시지 또는 `ErrorCode`를 함께 검증하는가?
- [ ] `./gradlew test`로 작성한 테스트와 기존 테스트가 모두 통과하는가?
