# Looky Java Code Convention

이 문서는 `looky-server`에서 새로 작성하거나 수정하는 Java·API·테스트 코드에 적용한다. 기본 스타일은 Google Java Style Guide로 두고, 객체 설계와 테스트 규칙은 아래의 Looky 기준을 함께 적용한다.

기존 코드가 이 기준과 다르더라도 이번 작업 범위와 직접 관련된 부분만 점진적으로 정리한다. 전체 코드를 일괄 포맷팅하거나 자동 재작성하지 않는다. 실제 API·DB·보안·모듈 계약과 충돌하면 계약을 우선하고, 예외 사유를 변경 설명에 남긴다.

## 1. 기본 기준

- Java 25, Spring Boot 4.1.0, Gradle Groovy DSL을 사용한다.
- 도메인 기준 package를 사용한다. 예: `com.looky.survey`, `com.looky.result`.
- 생성자 주입과 `final` dependency를 기본으로 사용한다. Lombok `@RequiredArgsConstructor`는 단순한 경우에만 사용한다.
- 전달만 하는 service, 한 구현체만을 위한 factory, 미래 요구사항용 abstraction을 추가하지 않는다.
- 계층과 객체는 이름이 아니라 책임과 실제 호출 흐름을 기준으로 나눈다.

## 2. Looky 객체 설계 및 메서드 체크리스트

다음 규칙은 새 코드와 수정 코드의 기본 상한이다.

1. Google Java Style Guide를 기준으로 작성한다.
2. 메서드 내부 제어 흐름의 들여쓰기는 한 단계까지만 허용한다. 중첩이 필요하면 guard clause, 메서드 추출, 객체의 책임 이동을 검토한다.
3. 삼항 연산자를 사용하지 않는다.
4. `else`를 사용하지 않는다. 조기 반환과 명시적인 상태 객체를 우선한다.
5. 도메인 의미가 있는 primitive와 String은 값 객체로 포장한다. 반복 인덱스, 프레임워크 필수 타입, 직렬화 경계의 단순 타입은 무리하게 포장하지 않는다.
6. 컬렉션은 일급 컬렉션으로 관리하고, 컬렉션에 대한 규칙과 연산을 해당 객체 안에 둔다.
7. 클래스의 인스턴스 변수는 3개 미만을 기본으로 한다. 3개 이상이면 책임 분리나 값 객체 추출을 검토한다.
8. 도메인 객체의 getter와 setter를 지양한다. 상태를 직접 노출하거나 외부에서 무조건 변경하게 하지 말고, 의도를 드러내는 행위 메서드를 제공한다.
9. 메서드 인자는 4개 미만으로 유지한다. 인자가 늘어나면 값 객체, command, parameter object로 묶는다.
10. 한 줄에 점(`.`) 하나만 사용한다. 메서드 체이닝과 깊은 객체 탐색은 지역 변수 추출이나 객체의 책임 이동으로 줄인다.
11. 클래스와 메서드는 단일 책임 원칙을 따른다.
12. 메서드 본문은 20줄 이내를 기본 상한으로 한다. 초과하면 책임을 나누거나 도메인 객체에 로직을 이동한다.
13. production code는 Red → Green → Refactor 방식의 TDD로 작성한다.

## 3. Google Java Style 세부 규칙

- 들여쓰기는 공백 2칸을 사용하고 tab을 사용하지 않는다. 연속 줄은 Google Java Style의 continuation indentation을 따른다.
- import wildcard를 사용하지 않는다. import는 정렬하고, 사용하지 않는 import는 제거한다.
- 클래스·인터페이스·enum은 UpperCamelCase, 메서드·지역 변수는 lowerCamelCase, 상수는 CONSTANT_CASE를 사용한다.
- 파일명은 public top-level type 이름과 일치시키고, 한 파일에 public top-level type을 하나만 둔다.
- 중괄호는 항상 사용하고 K&R 스타일을 따른다. 한 줄에 여러 문장을 작성하지 않는다.
- 한 줄은 100자를 기본 상한으로 한다. URL, 정규식, 생성된 코드처럼 예외가 필요한 경우 가독성을 우선하고 이유를 남긴다.
- public API의 이름과 주석은 실제 동작과 일치시킨다. 사용하지 않는 주석과 미래 작업을 위한 주석은 추가하지 않는다.
- 자동 포맷터나 정적 분석기를 도입할 때는 버전과 설정을 고정하고, 관련 없는 기존 코드까지 함께 포맷팅하지 않는다.

## 4. API 코드

- Controller는 HTTP 경계만 담당한다.
  - request validation
  - command 변환
  - application 호출
  - response 변환
- 비즈니스 규칙, DB 조회, JPA entity, 외부 SDK 호출을 Controller에 넣지 않는다.
- API 공개 계약과 Swagger annotation은 `SurveyApi` 같은 API interface에서 관리하고 Controller가 이를 구현한다.
- route, status, response wrapper, DTO schema, 오류 응답 문서는 실제 동작과 일치해야 한다.
- 성공 응답은 `ApiResponse<T>`를 사용한다.
- 요청 DTO의 단순 필수값·범위·형식 검증은 Jakarta Validation과 `@Valid`를 우선 사용한다.
- 입력 정규화, 여러 필드 간 조건, 도메인 불변식은 application 또는 domain에서 검증한다.
- persistence entity와 외부 provider model을 API response로 직접 노출하지 않는다.
- `GlobalExceptionHandler`의 기존 오류 응답 구조와 HTTP status 계약을 보존한다.

## 5. 모듈 경계와 의존성

- `looky-api`는 `looky-core` 계약에만 의존하고 infrastructure 구현체를 직접 import하지 않는다.
- `looky-core`에는 JPA, SQL, S3 SDK, OpenAI SDK를 넣지 않는다.
- `looky-infrastructure`가 core의 Repository/Client interface를 구현한다.
- JPA entity와 외부 provider model은 core record나 application result로 변환해 반환한다.
- 공통 코드가 실제로 둘 이상의 모듈에서 필요할 때만 `looky-common`에 둔다.
- 외부 구현이 하나뿐이라는 이유로 별도의 factory나 불필요한 abstraction을 만들지 않는다.

## 6. 도메인 상태와 결과 생성

- 도메인 불변식은 객체 생성과 상태 변경 경계에서 검증한다.
- 상태 변경은 setter 대신 의도를 드러내는 행위 메서드로 표현하고, 허용되지 않은 상태 전이를 차단한다.
- 결과 상태와 사분면 작업 상태를 섞지 않는다.
- 결과 생성은 `SELF` 완료, required `PEER` 수, `resultAvailableAt`, 재시도 횟수를 기준으로 한다.
- 이미지 생성은 사분면 단위로 처리하고, 성공한 사분면을 불필요하게 다시 생성하지 않는다.
- 캐릭터팩 key/version은 설문 snapshot과 함께 다루며, 활성 설정 변경이 기존 설문에 소급되지 않게 한다.

## 7. 민감정보와 운영 로그

- 비밀번호, API key, token, credential은 소스·커밋·예외 메시지·로그에 남기지 않는다.
- 이미지 prompt와 외부 provider 요청에는 원문 답변과 불필요한 개인 식별 정보를 넣지 않는다.
- 로그에는 원문 요청·응답·prompt 대신 필요한 이벤트, 식별 가능한 내부 ID, 상태, 소요 시간만 남긴다.
- 민감정보가 포함될 가능성이 있는 로그는 기본적으로 마스킹하고, 운영 로그로 남길 필요가 있는지 먼저 검토한다.

## 8. 테스트

Java production code 변경은 Red → Green → Refactor 순서로 진행한다.

1. 공개 동작이나 계약을 검증하는 실패 테스트를 먼저 작성한다.
2. 해당 테스트를 실제로 실행해 RED를 확인한다.
3. 통과에 필요한 최소 production code를 작성한다.
4. 관련 테스트와 전체 기준선을 실행한다.
5. GREEN 이후에만 구조를 정리한다.

테스트는 구현 세부나 mock 호출 횟수보다 관찰 가능한 결과를 우선 검증한다.

- HTTP status와 response body
- 저장된 상태와 migration 결과
- 권한·입력 검증 오류
- retry 후 최종 상태
- 외부 adapter에 전달된 핵심 요청

추가 규칙:

- 도메인·application 로직은 외부 네트워크 없이 빠른 단위 테스트로 검증한다.
- JPA, migration, provider adapter는 필요한 통합 테스트로 경계를 검증한다.
- 시간, 재시도, 외부 응답은 테스트에서 결정할 수 있어야 한다.
- 기능 변경에는 재현 가능한 회귀 테스트를 함께 추가한다.

## 9. 변경 전 점검

- 작업 전 `git status`, 실제 caller, public contract를 확인한다.
- 관련 모듈의 `AGENTS.md`, `docs/ARCHITECTURE.md`, `docs/ENGINEERING_BASELINE.md`를 읽는다.
- 기능 변경이 없는 정리라면 기존 API·DB·상태·로그 계약을 유지한다.
- 변경한 모듈의 컴파일과 테스트를 먼저 실행하고, 가능하면 전체 기준선도 실행한다.
- 컴파일·테스트가 실패하면 실패한 단계와 원인을 분리해 보고한다. 실행하지 않은 검증을 통과했다고 쓰지 않는다.

## 10. 점진 적용 시 예외

- `ResultGenerationService`와 `SurveyCommandService`는 여러 application port를 조합하는 유스케이스 orchestration 책임을 가진다. 따라서 인스턴스 변수 3개 미만과 생성자 인자 4개 미만을 억지로 맞추기 위해 의미 없는 wrapper나 factory를 추가하지 않는다. 새로운 책임이 생길 때 실제 흐름 단위로 분리한다.
- `ResultRecord`, `ResultAiUsage`와 API command/result record의 accessor는 persistence·serialization 경계의 데이터 접근자다. 이를 도메인 mutable getter로 간주해 setter를 추가하지 않는다.
- Repository, SDK adapter, JPA mapper의 primitive·String·다인자 호출은 외부 계약이 요구하거나 값 객체가 불변식을 제공하지 않는 경우 그대로 둔다. 도메인 의미와 불변식이 확인되는 값부터 포장한다.
- 기존 Java 전체를 일괄 포맷팅하지 않는다. Google Java Style을 목표로 하되, 포맷 전환만을 이유로 기능 변경 범위 밖의 diff를 만들지 않는다.
