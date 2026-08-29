# Looky Architectural Decisions

이 문서는 되돌리기 어렵거나 여러 기능에 영향을 주는 결정을 짧게 색인한다. 일반 구현 규칙은 [`ARCHITECTURE.md`](ARCHITECTURE.md), 운영 기준은 [`ENGINEERING_BASELINE.md`](ENGINEERING_BASELINE.md)에 둔다.

## 현재 결정

- [ADR-0001: API 실행 모듈과 infrastructure runtime 경계](adr/0001-api-module-boundary.md) — `looky-api`는 실행 진입점과 HTTP를 소유하고, infrastructure 구현은 runtime 결합으로 격리한다.
- `ApiResponse<T>` 공통 응답 wrapper와 상태형 결과 조회 계약을 유지한다. 유효한 `surveyCode`의 미완료 결과는 `payload.resultStatus`로 전달한다.
- 결과 이미지는 private S3에 저장하고 조회 시 presigned URL을 발급한다. 영구 public URL과 public bucket은 사용하지 않는다.
- OpenAI와 AWS SDK는 infrastructure에서만 사용하고, core는 `ResultNarrativeClient`, `ResultImageClient`, `ResultImageStorage`, `ResultUrlSigner` 포트에 의존한다.
- 설문에 character pack key/version을 snapshot으로 저장해 활성 pack 변경이 기존 설문에 소급되지 않게 한다.

## 현재 구현과 설계의 차이

캐릭터팩 metadata와 base asset 경계는 migration·core·infrastructure에 존재한다. 그러나 현재 결과 생성 경로는 version의 base asset을 사용하고 quadrant variant 선택과 `selected_variant_key` 연결은 완료되지 않았다. 이 항목은 관련 설계 문서와 현재 테스트를 함께 확인한다.

기능 요구사항과 구현 범위가 확정되기 전에는 새 ADR이나 전역 설정을 추가하지 않는다.
