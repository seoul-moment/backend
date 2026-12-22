# GMS(Spring AI) 연동 설정

AI 기능은 Spring AI의 OpenAI 클라이언트로 GMS를 호출합니다. 공통 설정은 `src/main/resources/application.yml`의 `spring.ai`에 있습니다.

---

## 1. 환경변수

| 환경변수 | 기본값 | 설명 |
| :--- | :--- | :--- |
| `GMS_KEY` | 없음 | GMS Key. 없어도 애플리케이션은 실행되고 LLM 호출만 실패합니다. |
| `GMS_BASE_URL` | `https://gms.ssafy.io/gmsapi/api.openai.com/v1` | GMS의 OpenAI 호환 주소. `/v1`까지 포함하고 `/chat/completions`는 붙이지 않습니다. |
| `GMS_CHAT_MODEL` | `gpt-6-luna` | 채팅 모델 ID |
| `GMS_REASONING_EFFORT` | `low` | 추론 강도. 모델이 지원하는 값을 사용합니다. |

- 로컬에서는 프로젝트 루트의 `.env`에 `GMS_KEY`를 추가합니다. `.env`는 Git에 포함되지 않습니다.
- 운영에서는 배포 전에 `backend-secret`에 `GMS_KEY`를 등록합니다.

---

## 2. 호출 규칙

- 호출 제한 시간은 12초이고 재시도하지 않습니다. 프론트엔드 요청 제한 시간(16초) 안에 실패 응답까지 보내기 위한 값입니다.
- 채팅 외 모델(임베딩, 이미지, 음성, 검수)은 자동 설정을 꺼 두었습니다.

---

## 3. 실제 호출 확인

> [!WARNING]
> 실제 요청이므로 GMS 크레딧이 차감됩니다.

GMS Key를 입력합니다.

```bash
read -rs GMS_KEY
```

기본 설정과 같은 주소·모델·추론 강도로 1회 호출합니다.

```bash
curl -sS --max-time 12 -w '\nHTTP %{http_code}, %{time_total}s\n' \
  https://gms.ssafy.io/gmsapi/api.openai.com/v1/chat/completions \
  -H "Authorization: Bearer $GMS_KEY" \
  -H 'Content-Type: application/json' \
  -d '{"model":"gpt-6-luna","reasoning_effort":"low","messages":[{"role":"user","content":"안녕하세요"}]}'
```

`HTTP 200`과 응답의 `model`, `usage`를 확인하고, 호출 전후의 GMS 잔여 크레딧을 비교합니다.
