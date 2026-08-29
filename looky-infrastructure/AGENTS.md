# looky-infrastructure AGENTS.md

This file provides module-specific guidance for `looky-infrastructure`. Apply it together with the repository root `AGENTS.md`.

## 역할

- JPA Entity, Spring Data Repository, core repository/client interface 구현체, persistence mapper, DB/JPA 설정을 관리한다.
- core가 정의한 interface를 구현하며, core가 infrastructure 구현체를 알지 못하게 한다.
- 런타임에서는 `looky-api`에 결합되지만, 컴파일 의존은 `looky-infrastructure → looky-core` 방향만 유지한다.

## 작업 규칙

- Spring Data Repository는 `{Feature}JpaRepository` 이름을 사용한다.
- core repository 구현체는 `{Feature}RepositoryImpl` 이름을 사용한다.
- JPA Entity는 `{Feature}JpaEntity` 이름을 사용한다.
- persistence mapper가 필요하면 `SamplePersistenceMapper`처럼 출처를 접두로 명시한다.
- infrastructure 구현체는 core의 domain/application record로 변환해서 반환한다. JPA Entity를 core나 api로 노출하지 않는다.
- `looky-api`에서 infrastructure 클래스를 직접 import해야 하는 구조를 만들지 않는다.
- JPA 설정과 repository scanning은 `support/jpa` 아래에 둔다.

## 패키지 기준

- `{feature}/persistence`: JPA Entity, Spring Data Repository, repository 구현체, persistence mapper
- `support/jpa`: JPA 설정, infrastructure wiring

## 검증

```bash
./gradlew :looky-infrastructure:test
./gradlew test
```
