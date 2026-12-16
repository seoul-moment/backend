---
name: pr
description: >-
  작업 브랜치의 변경사항을 원격에 푸시하고 GitHub Pull Request를 작성하거나 생성할 때 사용한다.
  PR 타겟 브랜치(develop), 제목 규칙([Type] 한글 요약), PR 템플릿과 사전 체크리스트 검증 시 활성화한다.
---

# PR (Pull Request 작성 및 생성 규칙)

프로젝트 PR 템플릿(`.github/PULL_REQUEST_TEMPLATE.md`)과 브랜치 전략(`main` + `develop`)에 맞춰 리뷰하기 쉬운 Pull Request를 생성한다.

## 1. 타겟(Base) 브랜치 규칙

- **일반 작업 브랜치** (`feature/*`, `fix/*`, `refactor/*`, `docs/*`, `test/*`, `chore/*`): **`develop`** 브랜치를 base로 지정한다 (`--base develop`).
- **배포 릴리즈 PR**: `develop` -> **`main`**.
- **긴급 수정 브랜치** (`hotfix/*`): **`main`** 으로 PR 생성 (이후 `develop`에도 변경분 동기화 안내).

> `gh pr create` 실행 시 기본 브랜치(`main`)로 잘못 열리지 않도록 반드시 **`--base develop`** 을 명시적으로 지정한다.

## 2. PR 제목 및 본문 양식

### 제목 형식
**`[Type] 한글 요약`** (예: `[Feat] 이메일 기반 로그인 API 구현`)
- 연결된 이슈 제목이나 대표 커밋과 동일한 Type 태그(`[Feat]`, `[Fix]`, `[Refactor]`, `[Docs]`, `[Test]`, `[Chore]`, `[Hotfix]`)를 사용한다.

### 본문 템플릿
`.github/PULL_REQUEST_TEMPLATE.md`의 섹션 구조를 그대로 유지한다.

```markdown
## 요약
- 어떤 작업을 했는지 한두 줄로 요약합니다.

## 주요 변경 사항
- 핵심 로직이나 구조가 바뀐 부분을 중심으로 정리합니다.

## 관련 이슈
- Closes #<이슈번호>

## 체크리스트
- [x] 로컬 환경에서 정상 동작 및 빌드 확인 완료
- [x] 불필요한 주석 및 콘솔/디버그 로그 제거
```

- 브랜치명(예: `feature/45-add-login`)에서 이슈 번호를 추출해 `Closes #45`를 자동 기입한다. 연결된 이슈가 없는 작업일 경우 사용자에게 확인하거나 해당 줄에 사유를 표기한다.

## 3. PR 생성 실행 절차

1. **변경분 전체 점검:**
   - `git fetch origin` 실행 후 `git log origin/develop..HEAD`와 `git diff origin/develop...HEAD`로 이번 PR에 포함되는 **모든 커밋과 파일 변경**을 확인한다 (최신 커밋 1개만 보고 요약하지 않는다).
   - `origin/develop`과 충돌(Conflict) 가능성이 있는지 확인한다.
2. **체크리스트 실검증:**
   - 빌드/테스트가 실제로 통과했는지, 디버그 로그(`console.log`, `System.out.println` 등)나 불필요한 주석이 남아 있지 않은지 확인한 뒤에만 `[x]`로 표시한다. 확인하지 못한 항목을 임의로 `[x]` 체크하지 않는다.
3. **PR 초안 출력 및 사용자 확인 (필수):**
   - `git push`나 `gh pr create`를 바로 실행하지 않고, 먼저 Base 브랜치, PR 제목, 본문 초안을 사용자에게 출력한다.
   - 초안 출력 시 원시 마크다운 코드 블록(```` ```markdown ````)으로 감싸지 않고, 사용자가 바로 읽기 좋게 렌더링된 일반 마크다운 형식으로 보여준다.
   - 사용자의 확인(승인)을 받은 뒤에만 원격 푸시 및 PR 생성을 진행한다.
4. **푸시 및 PR 생성 (승인 후 실행):**
   - 원격 브랜치 푸시: `git push -u origin HEAD`
   - 승인된 초안 내용을 템플릿 구조 그대로 마크다운 본문으로 변환해 PR 등록: `gh pr create --base develop --title "[Type] ..." --body "..."`
   - 생성 완료 후 PR 번호와 링크를 사용자에게 전달한다.
