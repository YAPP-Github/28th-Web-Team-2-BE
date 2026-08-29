# AGENTS.md

This file provides guidance to Codex when working with code in this repository.

## 빌드 및 실행

```bash
# 전체 빌드(JAR 생성)
./gradlew :looky-api:bootJar

# API 서버 실행
./gradlew :looky-api:bootRun

# 전체 테스트
./gradlew test

# 특정 모듈 테스트
./gradlew :looky-api:test
./gradlew :looky-core:test
./gradlew :looky-infrastructure:test
./gradlew :looky-common:test

# 단일 테스트 클래스 실행
./gradlew :looky-api:test --tests "com.looky.api.survey.SurveyControllerTest"
```

## 모듈 구조

```
컴파일 의존:
looky-api → looky-core → looky-common
looky-infrastructure → looky-core → looky-common

런타임 결합:
looky-api ⇢(runtimeOnly) looky-infrastructure
```

- **looky-common**: 공통 에러 코드/예외 계층, JSON/로깅 유틸리티, 공통 상수 등을 관리한다.
- **looky-core**: application 유스케이스, Service 인터페이스/구현, Repository/Client 추상화, 순수 도메인 모델과 도메인 예외를 관리한다.
- **looky-infrastructure**: JPA 엔티티, Spring Data/JDSL Repository 구현, persistence mapper, 외부 API client 구현, JPA/DB 설정,
  infrastructure test fixtures를 관리한다.
- **looky-api**: Spring Boot 애플리케이션 진입점, Web MVC REST API, request/response DTO, API 예외 처리,
  REST Docs 문서를 관리한다.

런타임 제어 흐름은 `api → core(Service) → Repository/Client 인터페이스 → infrastructure 구현체`로 흐르지만, 컴파일 의존 방향은
`infrastructure → core`이다. `core → infrastructure` 의존은 순환 의존과 core 순수성 파괴를 만들기 때문에 금지한다.

## 모듈별 지침

각 모듈에는 하위 `AGENTS.md`가 있다. 특정 모듈을 수정하기 전에는 해당 모듈의 `AGENTS.md`를 먼저 확인하고, 루트 지침과 함께 적용한다.

- `looky-api/AGENTS.md`: Web MVC, Controller, request/response DTO, Swagger, API 예외 처리 규칙
- `looky-core/AGENTS.md`: application service, domain, repository/client interface 규칙
- `looky-infrastructure/AGENTS.md`: JPA entity, repository 구현체, persistence mapper, DB 설정 규칙
- `looky-common/AGENTS.md`: 공통 에러 코드, 예외 계층, 공통 응답/유틸리티 규칙

## 기술 스택

- **언어/프레임워크**: Java 25 + Spring Boot 4 + JDK 25
- **ORM**: Spring Data JPA + QueryDSL
- **DB**: MySQL
- **API**: Spring WebMVC REST API
- **문서화**: Swagger
- **테스트**: JUnit 5 + Spring Boot Test

## 작업 규칙

- 모듈 컴파일 의존 방향(`api → core → common`, `infrastructure → core → common`)을 깨지 않는다.
- `looky-api`는 `looky-infrastructure`를 직접 import하지 않는다. `looky-api/build.gradle`에서는
  `runtimeOnly(project(":looky-infrastructure"))`만 허용하고 `implementation`/`api` 의존은 금지한다.
- `looky-core`는 JPA, DB, 외부 API 구현 세부를 몰라야 한다. core에는 Repository/Client 인터페이스와 유스케이스 로직만 둔다.
- DB 접근은 core `{Feature}Repository` 인터페이스와 infrastructure `{Feature}RepositoryImpl` 구현으로 분리한다.
  Spring Data Repository는 `{Feature}JpaRepository` 이름을 사용한다.
- 외부 연동은 core `{Feature}Client` 인터페이스와 infrastructure `{Feature}ClientImpl` 구현으로 분리한다.
- mapper는 출처를 접두로 명시한다. 예: `SamplePersistenceMapper`, `SampleExternalMapper`.
- support 패키지는 모듈 루트 `support/{기술}`에 둔다. 예: `api/support/{rest,graphql}`, `core/support/spring`,
  `infrastructure/support/jpa`.
- Java·API·테스트 코드를 변경하기 전 `docs/CODE_CONVENTION.md`, `docs/ARCHITECTURE.md`,
  `docs/ENGINEERING_BASELINE.md`를 확인하고, 기존 계약을 보존하는 범위에서 점진적으로 적용한다.

## Git 협업 규칙

GitHub Flow를 사용합니다. `main` 브랜치만 영구 유지하며, 이슈 생성 → 브랜치 → PR → 머지 순서로 진행합니다.

**브랜치 명명**
```
feat/{이슈번호}-{기능명}
fix/{이슈번호}-{버그명}
chore/{이슈번호}-{내용}
```

**커밋 메시지**
```
<type>: <변경 요약 (한글 또는 영문, 50자 이내)>
```

| 타입 | 용도 |
|---|---|
| `feat` | 새로운 기능 |
| `fix` | 버그 수정 |
| `refactor` | 기능 변경 없는 코드 개선 |
| `docs` | 문서 작성·수정 |
| `test` | 테스트 추가·수정 |
| `chore` | 빌드·설정 등 기타 |

- 브랜치 prefix와 커밋 타입은 독립적입니다. (`feat/` 브랜치에서 `fix:` 커밋 가능)
- 커밋 메시지에 이슈번호를 포함하지 않습니다.
- PR 본문에 `closes #번호`를 명시하면 머지 시 이슈가 자동으로 닫힙니다.
