# 모먼트서울 (Moment Seoul)

현장 GPS 인증을 통해 참여하는 실시간 동네(서울시 25개 자치구) 피드 및 AI 로컬 인사이트(브리핑·추천 Q&A) SNS 서비스입니다.

## 주요 기능

- **위치 기반 로컬 피드:** 현재 GPS 좌표가 속한 서울시 자치구(Zone) 인증 시 해당 동네의 게시글·댓글·좋아요 참여
- **지역 분위기 AI 브리핑:** 현재 위치한 구역의 최근 피드 흐름을 AI가 요약해 동네 분위기 한 줄 브리핑 제공
- **AI 지역 맞춤형 추천 (Q&A):** 동네 게시글·댓글 데이터를 기반으로 맛집, 숨은 명소 등 질문에 맞는 로컬 정보 추천
- **주민 / 방문객 구분:** 등록 동네와 현재 위치 일치 여부에 따라 주민·방문객 상태 구분
- **모바일 PWA & 가상 GPS (시연용):** 홈 화면 추가를 통한 모바일 웹앱 실행 및 원클릭 시연 지역 좌표 전환

## 기술 스택

| 구분 | 기술 |
| :--- | :--- |
| **Frontend** | JavaScript, Vue 3 (Vite), Pinia, Tailwind CSS, PWA (`vite-plugin-pwa`) |
| **Backend** | Java 25, Spring Boot 4, Spring Security, JWT, Spring AI (GMS), MyBatis, Swagger |
| **Database & Cache** | MySQL 8 (Spatial `MULTIPOLYGON` / `ST_Contains`), Redis |
| **Storage & Infra** | SeaweedFS (S3 호환), OCI (OKE) |

## 문서 구조

- [도메인 명세](./docs/domain/README.md) (`Member`, `Zone`, `Post`, `Comment`, `PostLike`)
- [백엔드 코드 컨벤션](./docs/convention.md) (`Domain` · `Mapper` · `Service` · `Controller` · `Test`)
- [시연용 Mock 데이터 적재](./docs/guide/mock-data.md)
- [GMS(Spring AI) 연동 설정](./docs/guide/gms.md)
- [동네 브리핑](./docs/guide/ai-briefing.md)
- [동네 추천 Q&A](./docs/guide/ai-question.md)
- [동네 인기 장소](./docs/guide/ai-popular-place.md)

## 개발 워크플로우

- **브랜치 전략:** `main` (배포) / `develop` (개발 통합) / `<type>/<이슈번호>-<영문-케밥-요약>` (작업 브랜치)
- **커밋 컨벤션:** `type: 한글 설명 (#이슈번호)`
- **AI 에이전트 가이드:** [`AGENTS.md`](./AGENTS.md) 및 [`.agents/skills/`](./.agents/skills/) (`issue` · `branch` · `implement` · `test` · `commit` · `pr` · `review`)