# ADR-0001: API 실행 모듈과 Infrastructure Runtime 경계

## 상태

Accepted

## 배경

`looky-server`는 HTTP API, 유스케이스, persistence, 외부 AI·스토리지를 하나의 실행 흐름으로 제공하지만 각 책임을 컴파일 단계에서 분리해야 한다. API가 JPA나 provider SDK를 직접 참조하면 core의 순수성과 교체 가능성이 약해지고, infrastructure를 compile-time API 계약으로 노출하게 된다.

## 결정

- `looky-api`는 Spring Boot 실행 진입점과 Web MVC API를 소유한다.
- `looky-core`는 application/domain 계약과 Repository·Client interface를 소유한다.
- `looky-infrastructure`는 core interface의 JPA·scheduler·OpenAI·S3 구현을 소유한다.
- `looky-common`은 여러 모듈이 실제로 공유하는 공통 예외와 최소 계약만 소유한다.
- API는 infrastructure에 `runtimeOnly`로 결합하고, core는 infrastructure에 의존하지 않는다.

허용되는 compile dependency는 다음과 같다.

```
looky-api → looky-core → looky-common
looky-infrastructure → looky-core → looky-common
```

## 대안

- 모든 코드를 `looky-api`에 둔다: 초기 이동은 쉽지만 경계와 테스트 격리가 약해진다.
- API가 infrastructure를 `implementation`으로 직접 참조한다: wiring은 단순하지만 HTTP 계층이 persistence/provider 구현에 결합된다.
- core가 infrastructure를 참조한다: 의존성 방향과 core 순수성을 깨뜨리므로 선택하지 않는다.

## 영향

- 외부 기술을 바꾸려면 infrastructure adapter와 설정을 수정한다.
- API 테스트는 core 계약과 필요한 test implementation을 사용한다.
- 신규 기능은 Controller → core use case → port → infrastructure adapter 흐름을 따른다.
- 기존 코드의 점진적 전환은 허용하지만, 전환 예외를 기능 범위와 함께 기록한다.
