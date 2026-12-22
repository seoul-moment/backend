# 시연용 Mock 데이터 적재

시연 구역(강남구·성동구)의 회원·게시글·댓글·좋아요를 생성해 DB에 적재합니다. 도메인 규칙은 `docs/domain/`을 따르며, 적재 과정에서 자동으로 검증합니다.

---

## 1. 생성되는 데이터

| 데이터 | 규모 | 내용 |
| :--- | :--- | :--- |
| 회원 | 120명 | 강남구·성동구 각 45명, 그 외 자치구 20명, 서울 비거주 7명, 시연 계정 3명 |
| 게시글 | 300건 | 강남구·성동구 각 150건, 시연 기준 최근 7일 내 분산 |
| 댓글·대댓글 | 약 1,500건 | 게시글 주제에 맞는 댓글, 대댓글은 depth 1 |
| 좋아요 | 약 5,400건 | 게시글별 0~49개 |

- 작성된 지 얼마 안 된 글에는 댓글·좋아요를 적게 배정하므로 댓글·좋아요 건수는 기준 일시에 따라 조금 달라질 수 있습니다.
- 게시글 이미지는 만들지 않습니다.
- 가게·전시·가격 등의 내용은 시연을 위해 지어낸 것으로 실제 정보가 아닙니다.

### 시연 계정

| 이메일 | 등록 동네 |
| :--- | :--- |
| `demo-gangnam@mock.momentseoul.test` | 강남구 |
| `demo-seongdong@mock.momentseoul.test` | 성동구 |
| `demo-visitor@mock.momentseoul.test` | 서울 비거주 |

시연 중 바로 글을 쓸 수 있도록 게시글·댓글·좋아요가 없습니다. 나머지 회원은 `mock001@mock.momentseoul.test` ~ `mock117@mock.momentseoul.test`이며, 모든 Mock 회원의 비밀번호는 같습니다.

---

## 2. 적재 방법

> [!WARNING]
> 다시 적재하면 기존 Mock 회원(`@mock.momentseoul.test`)과 그 게시글을 모두 삭제합니다. Mock 게시글·댓글에 일반 회원이 남긴 댓글·좋아요도 함께 삭제됩니다. 공용 DB에는 팀에 먼저 알린 뒤 실행하세요.

테이블과 Zone 경계 데이터(`src/main/resources/sql`)가 먼저 적재되어 있어야 합니다. `dev` 프로필은 애플리케이션을 한 번 실행하면 준비됩니다.

### ① 비밀번호 해시 준비

비밀번호(8자 이상)는 레포지토리에 남기지 않고 BCrypt 해시만 환경변수로 전달합니다.

```bash
read -rs MOCK_PASSWORD
```

```bash
export MOCK_PASSWORD_HASH="$(printf '%s' "$MOCK_PASSWORD" | docker run --rm -i httpd:2.4-alpine htpasswd -niBC 10 "" | tr -d ':\r\n')"
```

### ② 적재

`build-sql.sh`는 전체 SQL을 표준 출력으로 내보냅니다. 출력을 `mysql` 클라이언트에 연결해 적재합니다.

로컬 Docker Compose:

```bash
bash scripts/mock-data/build-sql.sh | docker compose exec -T mysql sh -c 'mysql -t -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'
```

그 외 DB:

```bash
bash scripts/mock-data/build-sql.sh | mysql -t -h {호스트} -u {사용자} -p {DB 이름}
```

### 시연 기준 일시 (`MOCK_NOW`)

작성 일시는 기준 일시로부터 최근 7일에 분산됩니다. 생략하면 실행 시점의 KST를 사용하므로 **시연 직전에 적재하는 것을 권장**합니다. 미리 적재해야 한다면 시연 일시를 지정합니다. 이 경우 시연 전까지는 일부 글의 작성 일시가 미래로 보입니다.

```bash
export MOCK_NOW='2026-12-31 14:00:00'
```

---

## 3. 검증

적재 마지막에 `05-verify.sql`이 규칙별 위반 건수와 구역별 건수를 출력합니다. 하나라도 위반하면 `ck_mock_data_rule_violated` 오류로 중단되고, 하나의 트랜잭션이므로 기존 데이터를 포함해 적재 전 상태로 되돌아갑니다.

Service를 통한 로그인·피드·댓글·좋아요 조회는 `MockDataScriptTest`에서 확인합니다.

```bash
./gradlew test --tests '*MockDataScriptTest'
```

---

## 4. 삭제

```bash
docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < scripts/mock-data/00-cleanup.sql
```

시연 중 탈퇴한 Mock 회원은 이메일이 `withdrawn_{member_id}`로 바뀌므로 삭제 대상에서 제외됩니다.
