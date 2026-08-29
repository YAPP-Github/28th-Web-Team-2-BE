# looky-common AGENTS.md

This file provides module-specific guidance for `looky-common`. Apply it together with the repository root `AGENTS.md`.

## 역할

- 여러 모듈에서 공유하는 에러 코드, 예외 계층, 공통 상수, 공통 유틸리티를 관리한다.
- 특정 도메인이나 특정 기술 구현에 종속되지 않는 코드만 둔다.

## 작업 규칙

- `looky-common`은 다른 looky 모듈에 의존하지 않는다.
- 도메인별 업무 로직, Web MVC DTO, JPA Entity, 외부 API 구현체를 common에 넣지 않는다.
- 공통 에러 코드는 호출자가 의미를 이해할 수 있도록 도메인 중심 이름을 사용한다.
- 공통 유틸리티는 실제로 둘 이상의 모듈에서 재사용될 때만 추가한다.
- 한 모듈에서만 쓰는 helper는 해당 모듈에 둔다.

## 검증

```bash
./gradlew :looky-common:test
./gradlew test
```
