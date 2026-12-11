---
name: branch
description: >-
  새로운 작업을 시작하기 위해 Git 브랜치를 생성하거나 전환할 때 사용한다. 브랜치 전략(main + develop)과
  브랜치 네이밍 컨벤션(예: feature/45-add-login)을 준수하여 분기할 때 활성화한다.
---

# Branch (Git 브랜치 전략 및 네이밍 규칙)

`main` + `develop` 브랜치 전략과 이슈 번호 기반 네이밍 규칙에 따라 안전하게 작업 브랜치를 생성한다.

## 1. 브랜치 구조 및 역할

- **`main`**: 배포 가능한 안정 버전만 유지하는 운영 브랜치 (직접 커밋 금지).
- **`develop`**: 기능 개발이 통합되는 기본 베이스 브랜치 (직접 커밋 금지, 모든 일반 작업 브랜치의 분기점이자 PR 타겟).
- **작업 브랜치**: `develop`에서 분기하여 작업 후 `develop`으로 PR을 보낸다 (머지 완료 후 삭제).
- **`hotfix/*`**: `main` 배포 환경에서 즉각 수정이 필요한 긴급 장애 발생 시에만 `main`에서 분기하여 `main`과 `develop`에 반영한다.

## 2. 작업 브랜치 네이밍 규칙

형식: **`<type>/<이슈번호>-<영문-케밥-요약>`** (`#` 기호 없이 작성)

| 브랜치 접두사 | 커밋 타입 | 매칭 이슈 태그 | 브랜치명 예시 |
| :--- | :--- | :--- | :--- |
| `feature/` | `feat` | `[Feat]` | `feature/45-add-login` |
| `fix/` | `fix` | `[Fix]` | `fix/52-fix-token-expiry` |
| `refactor/` | `refactor` | `[Refactor]` | `refactor/60-clean-auth-filter` |
| `docs/` | `docs` | `[Docs]` | `docs/18-update-api-spec` |
| `test/` | `test` | `[Test]` | `test/63-add-auth-unit-test` |
| `chore/` | `chore` | `[Chore]` | `chore/12-setup-lint-config` |
| `hotfix/` | `fix` | `[Hotfix]` | `hotfix/91-patch-prod-cors` |

### 세부 작성 규칙
- **소문자 영문, 숫자, 하이픈(`-`)만 사용**한다 (한글, 대문자, 공백, 언더스코어 `_`, `#` 사용 금지).
- 영문 요약은 작업의 핵심이 드러나도록 **2~4단어 이내**로 간결하게 작성한다 (예: `add-login`, `update-member-profile`).
- 연결할 이슈 번호가 없다면 먼저 이슈 생성을 제안(`issue` 스킬 활용)하고, 사용자가 이슈 없이 진행하겠다고 명시한 경우에만 `<type>/<영문-케밥-요약>` 형식을 사용한다.

## 3. 브랜치 생성 절차

1. **현재 상태 확인 (`git status`):**
   - 커밋되지 않은 로컬 변경사항이 남아 있다면 임의로 덮어쓰지 않고 사용자에게 처리 방법(커밋, `git stash`, 변경사항 유지 이동 여부)을 먼저 확인한다.
2. **원격 최신화 (`git fetch origin`):**
   - 항상 최신 원격 기준점을 가져온 뒤 분기한다.
   - 프로젝트 초기 단계라 원격/로컬에 아직 `develop` 브랜치가 없다면 사용자에게 확인한 뒤 `main`에서 `develop`을 먼저 생성할지 결정한다.
3. **분기 및 전환:**
   - 일반 작업: `git switch -c <브랜치명> origin/develop` (로컬 트래킹 설정이 꼬이지 않도록 필요 시 `--no-track` 옵션 함께 사용: `git switch -c <브랜치명> --no-track origin/develop`).
   - 긴급 패치(`hotfix/*`): `git switch -c hotfix/<번호>-<요약> --no-track origin/main`.
4. **결과 안내:**
   - 생성된 브랜치명과 기준 커밋(`origin/develop` 최신 커밋 해시)을 짧게 확인해 준다.
