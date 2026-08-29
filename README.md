# looky-server

`looky`는 본인과 지인의 설문 응답을 모아 조하리 창 관점의 결과를 제공하는 백엔드다. 사용자는 설문을 만들고, 본인(`SELF`)과 지인(`PEER`)의 응답을 수집한 뒤, 네 가지 사분면별 해석과 이미지를 조회한다.

이 문서는 현재 저장소의 제품 범위와 실행 경로를 요약한다. 설계 문서에만 적힌 기능은 구현된 것으로 간주하지 않으며, 현재 계약은 checked-in 코드·설정·테스트로 확인한다.

## 현재 제품 흐름

1. 사용자가 설문을 생성한다.
2. 설문 소유자와 지인이 각각 응답 세션을 시작하고 답변을 제출한다.
3. 본인 응답 1건과 필요한 지인 응답 3건이 완료되면 결과 생성 후보가 된다.
4. 결과 생성기가 응답 스냅샷을 바탕으로 전체 해석과 사분면별 해석·이미지 프롬프트를 만든다.
5. 이미지 생성과 저장이 모두 끝나면 결과 상태가 `READY`가 된다.
6. 결과 조회 API는 상태와 함께 사분면별 해석, 이미지 URL을 반환한다.

결과 사분면은 `OPEN`, `BLIND`, `HIDDEN`, `UNKNOWN`이다. 현재 결과 생성 설정은 `gpt-5.4-mini`, `gpt-image-2`, 최대 3회 재시도, 24시간 presigned URL을 사용한다.

## API 표면

| Method | Path | 역할 |
| --- | --- | --- |
| `GET` | `/api/v1/health` | 서버 상태 확인 |
| `POST` | `/api/v1/surveys` | 설문 생성 |
| `POST` | `/api/v1/surveys/{surveyCode}/submissions` | 응답 세션 시작 |
| `POST` | `/api/v1/submissions/{submissionId}` | 답변 제출 |
| `GET` | `/api/v1/surveys/{surveyCode}/status` | 설문·결과 상태 조회 |
| `GET` | `/api/v1/surveys/{surveyCode}/result` | 결과 조회 |

모든 성공 응답은 `ApiResponse<T>` 공통 래퍼를 사용한다. 결과가 아직 준비되지 않은 경우에도 유효한 `surveyCode`라면 HTTP `200`과 `payload.resultStatus`로 상태를 전달한다.

## 모듈

| Module | 책임 |
| --- | --- |
| `looky-api` | Spring Boot 진입점, Web MVC, Controller, request/response DTO, Swagger, API 예외 처리 |
| `looky-core` | 유스케이스, 도메인 상태, Repository/Client 인터페이스, 결과 생성 orchestration |
| `looky-infrastructure` | JPA, Flyway, scheduler, OpenAI·S3 구현, persistence mapper |
| `looky-common` | 여러 모듈이 공유하는 예외와 최소 공통 계약 |

컴파일 의존성은 `looky-api → looky-core → looky-common`, `looky-infrastructure → looky-core → looky-common` 방향을 유지한다. API와 infrastructure의 결합은 `looky-api`의 `runtimeOnly` 경계로 둔다.

## 실행과 검증

```
./gradlew test
./gradlew :looky-api:bootJar
./gradlew projects
```

로컬 데이터베이스는 `local` 프로필의 H2 MySQL 호환 모드를 사용하고, 운영 프로필은 환경변수로 주입한 MySQL과 S3를 사용한다. 상세 설정은 [`docs/ENGINEERING_BASELINE.md`](docs/ENGINEERING_BASELINE.md)를 확인한다.

## 문서

- [`CONTEXT.md`](CONTEXT.md): 제품·도메인 용어와 금지된 해석
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md): 모듈·계층·호출 경계
- [`docs/CODE_CONVENTION.md`](docs/CODE_CONVENTION.md): Java·API·테스트 규칙
- [`docs/ENGINEERING_BASELINE.md`](docs/ENGINEERING_BASELINE.md): 설정·보안·검증 기준
- [`docs/GIT_CONVENTION.md`](docs/GIT_CONVENTION.md): Issue·Branch·Commit·PR 규칙
- [`docs/DECISION.md`](docs/DECISION.md): 되돌리기 어려운 결정 목록
- [`docs/agents/domain.md`](docs/agents/domain.md): agent가 도메인 문서를 읽는 순서
- [`docs/agents/issue-tracker.md`](docs/agents/issue-tracker.md): GitHub Issue/PR 처리 규칙
- [`docs/agents/triage-labels.md`](docs/agents/triage-labels.md): 실제 저장소 label과 triage 상태 매핑
- [`docs/superpowers/specs/`](docs/superpowers/specs/): 기능별 설계 문서
- [`docs/handoffs/`](docs/handoffs/): 특정 시점의 인수인계·검증 기록

## 구현 상태를 읽는 법

`character_packs`, `character_pack_versions`, `character_pack_variants`와 설문 snapshot 필드는 migration과 코드에 존재한다. 다만 현재 `ResultGenerationService`는 사분면별 variant asset을 선택하지 않고 version의 base asset을 참조하며, `selected_variant_key`를 `null`로 저장한다. 캐릭터팩 메타데이터 도입과 quadrant별 variant 연결은 설계와 부분 구현을 구분해서 다뤄야 한다.
