# AGENTS.md — Moment Seoul Backend (모먼트서울 백엔드)

현장 GPS 인증을 통해 참여하는 실시간 동네(서울시 25개 자치구) 피드 및 AI 로컬 인사이트(브리핑·추천 Q&A) SNS 서비스의 **백엔드 전용 레포지토리**다. (프론트엔드는 별도 레포지토리로 분리되어 있다.)

---

## 1. 기술 스택

- **Language & Framework:** Java 25, Spring Boot 4, Spring Security, JWT (Access / Refresh Rotation)
- **Persistence & Cache:** MyBatis, MySQL 8 (Spatial `MULTIPOLYGON` / `ST_Contains`), Redis (AI 브리핑 캐싱, AI 질문 일일 사용량 카운터, JWT Refresh·블랙리스트)
- **AI & Storage:** Spring AI (GMS 연동), SeaweedFS (S3 호환 이미지 스토리지)
- **Docs & Infra:** Swagger (`springdoc-openapi`), OCI (OKE)

---

## 2. 설계 문서 (Single Source of Truth)

구현·수정·리뷰 전 반드시 관련 문서를 먼저 확인한다. 미확정 사항을 임의로 추측해 구현하지 않으며, 합의된 설계 변경 시 문서도 함께 갱신한다.

- **도메인 명세 (필드·제약조건):** `docs/domain/README.md` (`member.md`, `zone.md`, `post.md`, `comment.md`, `post-like.md`)
- **코드 컨벤션 (계층별 작성 규칙):** `docs/convention.md`
- **컨트롤러 파라미터 주입 (`@LoginMemberId`, `@CurrentZone` 사용법):** `docs/guide/login-member-id.md`, `docs/guide/current-zone.md`
- **API 문서화 (SwaggerConfig · ControllerDoc 규칙):** `docs/swagger.md`

---

## 3. 백엔드 공통 구현 규칙

- **API 및 코드 규약:**
  - Base URL은 `/api/v1`, JSON 필드는 **camelCase**, DB 컬럼은 **snake_case**, 일시는 ISO-8601 KST(`+09:00`) 형식을 사용한다.
  - 모든 API 응답은 공통 응답 구조(`ApiResponse`: `{ result, data, error }`)로 감싸며, 비즈니스 예외는 `CoreException`과 도메인별 `ErrorCode` 구현 Enum을 사용한다.
  - 계층별(Domain, Mapper, Service, Controller, Test) 상세 코드 작성 규칙은 반드시 `docs/convention.md`를 따른다.
  - 새 에러 코드가 필요하면 팀과 먼저 정의한 뒤 구현한다.
- **인증 및 위치 처리:**
  - 인증 헤더(`Authorization: Bearer {accessToken}`)는 Security JWT 필터에서 검증하고 블랙리스트 여부를 확인한다.
  - 컨트롤러에서 로그인 회원 ID가 필요할 때는 `@LoginMemberId Long memberId`를 사용한다 (`docs/guide/login-member-id.md`).
  - 위치 헤더(`X-Latitude`, `X-Longitude`)는 컨트롤러마다 중복 파싱하지 않고 `@CurrentZone Zone zone` (`CurrentZoneArgumentResolver`)으로 Zone 판정(`LOC-01`)을 일괄 처리한다 (`docs/guide/current-zone.md`).
- **MySQL 8 공간 타입 & MyBatis 주의사항:**
  - `SRID 4326`에서 WKT `POINT(경도 위도)`를 생성할 때 반드시 `'axis-order=long-lat'` 옵션을 명시한다 (`docs/domain/zone.md`).
  - MyBatis에는 Geometry 기본 매핑이 없으므로 `SELECT *`를 금지하고 필요한 스칼라 컬럼만 명시적으로 조회한다.
  - 소프트 삭제 도메인(`post`, `comment`) 조회 시 `status = 'ACTIVE'` 필터링 조건을 누락하지 않는다.
- **보안 및 코드 위생:**
  - 시크릿 키, DB 비밀번호, 외부 API 키 등을 코드나 설정 파일에 평문 하드코딩하지 않고 환경변수로 분리한다.
  - 요청된 작업 범위를 벗어난 주변 코드 리팩토링이나 과도한 추상화를 지양하고, 작업 완료 시 임시 디버그 로그와 죽은 주석을 제거한다.

---

## 4. Git 및 협업 워크플로우

- **브랜치 전략:** `main`(배포) + `develop`(개발 통합 기본 타겟). 두 브랜치에는 직접 커밋하지 않는다.
- **작업 브랜치명:** `<type>/<이슈번호>-<영문-케밥-요약>` (예: `feature/45-add-login`, `fix/52-fix-token-expiry`)
- **커밋 메시지:** `type: 한글 설명 (#N)` (소문자 6종: `feat`, `fix`, `refactor`, `docs`, `test`, `chore`)
  - **`Co-Authored-By`를 포함한 어떤 trailer도 커밋 메시지에 넣지 않는다.**
  - `git add -A`, `git add .` 대신 작업한 파일 경로만 명시적으로 stage한다.
- **단계별 전용 스킬 (`.agents/skills/`):**
  - 이슈 작성/등록: `.agents/skills/issue/SKILL.md` (`/issue`)
  - 작업 브랜치 생성: `.agents/skills/branch/SKILL.md` (`/branch`)
  - 기능 구현 및 검증: `.agents/skills/implement/SKILL.md` (`/implement`)
  - 테스트 작성 및 실행: `.agents/skills/test/SKILL.md` (`/test`)
  - 스테이징 및 커밋: `.agents/skills/commit/SKILL.md` (`/commit`)
  - PR 생성(`--base develop`): `.agents/skills/pr/SKILL.md` (`/pr`)
  - 코드 및 PR 리뷰: `.agents/skills/review/SKILL.md` (`/review`)
