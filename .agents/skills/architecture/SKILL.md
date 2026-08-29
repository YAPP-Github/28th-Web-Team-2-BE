---
name: architecture
description: Java 백엔드의 presentation, application, domain, infrastructure 계층과 현재 의존성 경계를 검토할 때 사용합니다.
---

# 아키텍처

## 실제 구조

현재 프로젝트는 기능과 모듈을 함께 기준으로 계층을 나눈다.

- `looky-api/com.looky.api`: HTTP Controller, 요청·응답 DTO, Swagger 계약과 API 예외 처리
- `looky-core/com.looky.<feature>`: 유스케이스, application DTO·port, 순수 domain 모델
- `looky-infrastructure/com.looky.<feature>`: JPA, Flyway, S3와 외부 API 구현
- `looky-common/com.looky.common`: 여러 모듈이 실제로 공유하는 예외·상수·유틸리티

## 강제할 최소 규칙

- `looky-core`는 `looky-infrastructure`에 의존하지 않는다.
- `looky-api`는 `looky-infrastructure`를 컴파일 의존하지 않고 runtimeOnly 결합만 사용한다.
- `domain`은 Spring, JPA, AWS와 같은 외부 기술에 의존하지 않는다.
- DB와 외부 API 접근은 core의 Repository/Client 계약과 infrastructure 구현으로 분리한다.
- 도메인 사이 직접 참조는 기존 사례와 요구사항을 확인한 뒤 최소화한다.

현재 경계는 Gradle 의존성과 production import를 먼저 확인한다. 전용 architecture test를 추가할 때는 실제 모듈·패키지를 기준으로 작성한다. 새 추상화는 구현이 둘 이상이거나 테스트·교체 필요가 실제로 있을 때만 만든다.

## 변경 전 질문

1. 같은 역할의 클래스나 패턴이 이미 있는가?
2. DB 변경이면 Java 코드와 분리된 Flyway migration이 필요한가?
3. 트랜잭션 안에서 외부 네트워크 호출을 하고 있지 않은가?
4. 삭제 순서와 FK 제약을 테스트했는가?

## 완료 확인

```bash
./gradlew projects --no-daemon
./gradlew test --no-daemon
./gradlew check --no-daemon
```
