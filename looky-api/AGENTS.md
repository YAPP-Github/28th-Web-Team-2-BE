# looky-api AGENTS.md

This file provides module-specific guidance for `looky-api`. Apply it together with the repository root `AGENTS.md`.

## 역할

- Spring Boot 애플리케이션 진입점과 Web MVC REST API를 관리한다.
- Controller, request/response DTO, Swagger 문서화, API 예외 처리, Web 계층 설정을 관리한다.
- HTTP 요청을 core application use case로 전달하고, core 결과를 API 응답으로 변환한다.

## 작업 규칙

- `looky-api`는 HTTP 경계만 책임진다. 비즈니스 규칙, 상태 전이, DB 접근 로직을 Controller나 DTO에 넣지 않는다.
- core의 application interface와 DTO에 의존한다. `*.persistence`, `com.looky.support.jpa`, JPA Entity, infrastructure 구현체를 import하지 않는다.
- Controller는 request 검증, command 변환, response 변환만 얇게 수행한다.
- 요청 DTO는 Bean Validation을 우선 사용하고, 입력 정규화가 필요하면 record compact constructor에서 처리한다.
- API 응답은 공통 응답 구조인 `ApiResponse<T>`를 사용한다.
- validation/domain 예외는 `GlobalExceptionHandler`에서 공통 에러 응답으로 변환한다.
- API 계약을 바꾸면 Controller와 request/response DTO의 Swagger annotation을 함께 갱신한다.
- 리소스 별 컨트롤러 클래스를 만들고, 기능별로 메서드를 나눈다. 하나의 `ApiController`에 모든 API를 몰아넣지 않는다.

## 검증

```bash
./gradlew :looky-api:test
./gradlew :looky-api:bootJar
```
