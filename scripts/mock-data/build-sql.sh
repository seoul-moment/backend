#!/usr/bin/env bash
# Mock 데이터 적재 SQL을 하나의 트랜잭션으로 묶어 표준 출력으로 내보낸다.
# 사용법은 docs/guide/mock-data.md 참고
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")"

fail() {
    echo "$1" >&2
    exit 1
}

password_hash="${MOCK_PASSWORD_HASH:-}"
mock_now="${MOCK_NOW:-}"

[[ "$password_hash" =~ ^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$ ]] \
    || fail "MOCK_PASSWORD_HASH 환경변수에 BCrypt 해시를 지정해 주세요."
[[ -z "$mock_now" || "$mock_now" =~ ^[0-9]{4}-[0-9]{2}-[0-9]{2}\ [0-9]{2}:[0-9]{2}:[0-9]{2}$ ]] \
    || fail "MOCK_NOW는 'YYYY-MM-DD HH:MM:SS' 형식(KST)이어야 합니다."

echo "SET NAMES utf8mb4;"
echo "SET @mock_password_hash = '${password_hash}';"
if [[ -n "$mock_now" ]]; then
    echo "SET @mock_now = '${mock_now}';"
else
    echo "SET @mock_now = NULL;"
fi
echo "START TRANSACTION;"
cat 00-cleanup.sql 01-member.sql 02-post-place.sql 02-post-template.sql 02-post.sql \
    03-comment.sql 04-post-like.sql 05-verify.sql
echo "COMMIT;"
