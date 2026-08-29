---
name: api-patterns
description: Java Spring MVC API를 추가하거나 변경할 때 현재 응답, 검증, 인증, 예외 처리 계약을 따르는 방법입니다.
---

# API 패턴

## 먼저 확인할 파일

- 같은 기능의 `looky-api` Controller와 DTO
- `looky-common`의 `ErrorCode`, `LookyException`과 `looky-api`의 `GlobalExceptionHandler`
- `looky-api`의 `support/response`와 `support/error` 설정

## 현재 계약

1. 성공 응답은 현재 API의 `ApiResponse<T>` 계약을 유지한다. 직접 record 반환으로 임의 변경하지 않는다.
2. 실패는 현재 `LookyException`/`ErrorCode`와 `GlobalExceptionHandler` 계약을 재사용한다.
3. 요청 DTO는 `looky-api` 기능 패키지에, 서비스 결과 DTO와 port는 `looky-core` 기능 패키지에 둔다.
4. 외부 입력은 Jakarta Validation 또는 도메인 생성자에서 검증한다. 인증 주체는 기존처럼 `@AuthenticationPrincipal`에서 받는다.
5. 새 공개 API는 `SecurityConfig`의 HTTP 메서드와 경로를 함께 검토한다.
6. 기존 `SurveyApi` 같은 Swagger 계약 인터페이스가 있으면 Controller와 계약을 함께 변경한다. 실제 계약보다 앞선 설명은 쓰지 않는다.

## 구현 순서

`Request -> looky-api -> looky-core -> looky-infrastructure -> Response`

- 기존 도메인 구조와 이름을 재사용한다.
- 단일 구현만 필요한 경우 새 port, converter, wrapper를 만들지 않는다.
- HTTP 상태와 응답 필드는 MockMvc 계약 테스트로 고정한다.
- 내부 예외나 AWS 세부 정보는 응답에 노출하지 않는다.

## 완료 확인

```bash
./gradlew :looky-api:test --tests '*ControllerTest' --no-daemon
./gradlew check --no-daemon
```
