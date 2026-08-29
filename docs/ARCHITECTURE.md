# Looky Backend Architecture

이 문서는 현재 `looky-server`의 모듈·계층·호출 경계를 설명한다. 설계 문서와 실제 구현이 다르면 코드·설정·테스트를 우선 확인하고 차이를 남긴다.

## 문서 상태

- **현재 구조**: 현재 source tree와 Gradle 의존성에서 확인되는 경계
- **권장 방향**: 새 코드와 기능 변경에 적용할 경계
- **전환 예외**: 기존 호출자 보존을 위해 남은 예외. 구체적인 파일과 제거 조건을 함께 기록한다.
- **검증**: `./gradlew projects`, 관련 모듈 테스트, 전체 `./gradlew test`

## 1. 모듈 경계

```
looky-api ───────────────▶ looky-core ─────────▶ looky-common
     │                          ▲
     └──── runtimeOnly ─────────┘
                 looky-infrastructure
```

| 모듈 | 책임 | 두지 않는 것 |
| --- | --- | --- |
| `looky-common` | 공통 예외, error code, 여러 모듈이 실제로 공유하는 최소 계약 | 도메인 업무 로직, JPA, HTTP DTO |
| `looky-core` | 설문·응답·결과 유스케이스, 도메인 상태, Repository/Client 포트, 생성 orchestration | JPA, SQL, S3 SDK, OpenAI SDK |
| `looky-infrastructure` | JPA entity/repository, Flyway, scheduler, OpenAI·S3 adapter, persistence mapper | API Controller, HTTP request/response |
| `looky-api` | Spring Boot 진입점, Controller, request/response DTO, Swagger, API 예외 처리 | DB 접근, 외부 provider 호출, 핵심 비즈니스 규칙 |

컴파일 의존성은 다음 방향만 허용한다.

- `looky-api → looky-core`
- `looky-api → looky-common`
- `looky-infrastructure → looky-core`
- `looky-infrastructure → looky-common`
- `looky-api -(runtimeOnly)-> looky-infrastructure`

`looky-api`가 infrastructure 구현 클래스를 직접 import하거나 `looky-core`가 infrastructure를 import하면 경계를 깨는 변경이다.

## 2. 제품 흐름과 기술 흐름

```
SurveyController
  → SurveyService / SurveyCommandService
  → SurveyRepository
  ← infrastructure persistence adapter
  → database

ResultGenerationScheduler
  → ResultGenerationService
  → ResultNarrativeClient
  → ResultImageClient → ResultImageStorage
  → ResultRepository
  → private S3 / database

SurveyController
  → ResultQueryService
  → ResultRepository → ResultUrlSigner
  → ApiResponse<SurveyResultResponse>
```

결과 생성의 입력은 완료된 `SELF`와 `PEER` 응답의 질문·답변 스냅샷이다. 결과는 전체 해석과 네 사분면 작업으로 나뉘며, 이미지 작업은 사분면별 상태와 재시도 횟수를 가진다.

## 3. 계층 책임

### API

- HTTP method/path, 입력 검증, request-to-command 변환, result-to-response 변환을 담당한다.
- Swagger 계약은 `SurveyApi` 같은 API 인터페이스에 둔다.
- 성공 응답은 `ApiResponse<T>`를 사용한다.
- `GlobalExceptionHandler`가 validation·domain 예외를 공통 오류 응답으로 변환한다.
- Controller에서 JPA entity, infrastructure repository, SDK 모델을 참조하지 않는다.

### Core application

- 사용자 행동 단위의 유스케이스를 구현한다.
- 결과 생성처럼 여러 포트를 조합하는 흐름의 순서·상태·재시도 정책을 담당한다.
- 외부 기술은 `ResultNarrativeClient`, `ResultImageClient`, `ResultImageStorage`, `ResultUrlSigner` 같은 포트로만 참조한다.
- API 응답 형식이나 HTTP 상태 코드에 의존하지 않는다.

### Domain

- `SurveyStatus`, `ResultStatus`, `SubmitterType`, `ResultQuadrantType`, 작업 상태처럼 제품 상태와 불변식을 표현한다.
- 도메인 규칙을 Controller와 JPA entity에 흩어 놓지 않는다.
- `ResultStatus`의 의미와 `resultAvailableAt`, peer 수 조건은 설문·결과 유스케이스에서 함께 검증한다.

### Infrastructure

- JPA entity를 core record로 변환한다.
- OpenAI와 S3 호출을 core port의 구현으로 격리한다.
- scheduler는 core의 결과 생성 유스케이스를 호출하되 생성 규칙을 다시 구현하지 않는다.
- DB migration과 entity의 컬럼 계약을 함께 유지한다.

## 4. 객체 소유

| 객체 | 소유 |
| --- | --- |
| HTTP `Request` / `Response` | `looky-api` |
| Application command/result/record | `looky-core` |
| Domain enum와 규칙 | `looky-core` |
| JPA entity/repository/SDK model | `looky-infrastructure` |
| 공통 error code/exception | `looky-common` |

## 5. 결과 생성 경계

결과 생성은 다음 순서를 기본으로 한다.

1. scheduler가 후보 설문을 조회한다.
2. `SELF` 완료와 required `PEER` 수를 확인한다.
3. 조건부 상태 변경으로 중복 생성을 막는다.
4. narrative가 없으면 응답 스냅샷을 읽어 AI narrative를 저장한다.
5. 미완료 사분면만 이미지 생성·업로드한다.
6. 성공한 사분면은 재시도하지 않고, 실패한 사분면만 다시 시도한다.
7. 네 사분면이 모두 `IMAGE_READY`가 되면 결과를 `READY`로 전환한다.

`ResultRecord`의 사분면 목록은 core의 `ResultQuadrants` 일급 컬렉션으로 감싼다. 사분면 조회,
이미지 생성 후보 선별, 이미지 상태와 재시도 판정은 이 객체가 담당하고, API 응답과 persistence port는
기존 `List` 기반 계약을 유지한다.

외부 호출은 가능한 한 DB 트랜잭션을 오래 점유하지 않는다. provider 예외는 infrastructure에서 의미 있는 runtime 오류로 변환하고, core는 작업 단위 실패와 재시도를 결정한다.

## 6. 캐릭터팩의 현재 경계

캐릭터팩 메타데이터는 `looky-core`의 `CharacterPackRepository`와 `looky-infrastructure`의 JPA 구현으로 나뉜다. 설문은 pack key/version을 snapshot으로 보관하고, 이미지 요청은 reference asset key 목록을 전달할 수 있다.

현재 구현에는 다음 전환 상태가 있다.

- migration과 repository는 base asset·quadrant variant metadata를 갖는다.
- 현재 `ResultGenerationService`는 version의 base asset 하나를 이미지 provider에 전달한다.
- `selected_variant_key` 저장 경계는 존재하지만 현재 생성 경로에서 `null`을 넘긴다.
- 따라서 quadrant별 variant 선택은 “메타데이터 기반이 준비된 기능”이지, 현재 실행 경로에서 완료된 기능으로 문서화하지 않는다.

## 7. 전환 규칙

- 기존 `application/dto` 구조를 전체 이동하지 않고 기능을 수정하는 범위에서 정리한다.
- 단순 전달용 service·use case·adapter를 연속으로 쌓지 않는다.
- 외부 기술 격리에 실제 목적이 있을 때만 port/interface를 추가한다.
- 이름만 바꾼 계층, 한 구현체만을 위한 factory, 미래 요구사항용 설정은 추가하지 않는다.
- 구조 변경 후 `./gradlew test`와 관련 모듈 테스트를 실행하고, 문서와 코드의 차이를 함께 보고한다.
