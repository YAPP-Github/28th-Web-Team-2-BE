---
name: testing
description: Java 백엔드의 JUnit Jupiter, AssertJ, Mockito, MockMvc와 Spring Boot 통합 테스트를 현재 looky 모듈 경계에 맞게 설계할 때 사용합니다.
---

# Testing Workflow

## Scope and source truth

- 테스트를 시작하기 전에 실제 production class, endpoint, repository, test profile을 확인한다.
- 존재하지 않는 기능이나 테스트 대상을 예시에서 복사해 만들지 않는다.
- 실제 production class가 추가되면 책임별 테스트 클래스를 별도로 만든다.
- 하나의 테스트 클래스는 하나의 production 책임만 검증한다. Service와 Controller 테스트를 한 클래스에 섞지 않는다.
- 공통 base class, 거대한 fixture, 범용 test utility는 반복이 실제로 확인될 때만 추가한다.

## Test responsibility map

| Production target | Test boundary | Test type |
| --- | --- | --- |
| `looky-core` domain/application | `looky-core/src/test` | JUnit Jupiter unit test |
| `looky-infrastructure` persistence/client | `looky-infrastructure/src/test` | unit or Spring integration test |
| `looky-api` Controller | `looky-api/src/test` | `@WebMvcTest` + `MockMvc` |
| API-to-core flow | `looky-api/src/test/**/*IntegrationTest.java` | `@SpringBootTest` + test profile |

## Test environments

### Common

- JUnit 5 Jupiter를 사용한다.
- AssertJ로 결과를 검증하고, Mockito는 실제 경계를 대체해야 할 때만 사용한다.
- 테스트 이름은 행동과 기대 결과를 드러내야 한다.
- 외부 네트워크나 개발자 로컬 상태에 의존하지 않는다.

### Controller slice

- Spring MVC slice는 `@WebMvcTest(TargetController.class)`로 구성한다.
- HTTP 요청은 `MockMvc`로 실행하고 상태 코드, content type, JSON body, validation error를 검증한다.
- 현재 Spring Boot 4 테스트의 인접 패턴인 `@MockitoBean`을 재사용할 수 있다.
- `@MockBean`은 새로 도입하지 않는다. 기존 테스트가 `@TestConfiguration`을 사용하면 그 패턴을 따른다.
- MVC 계약만 필요한 단순 Controller는 `MockMvcBuilders.standaloneSetup(...)`을 사용할 수 있지만, validation·converter·MVC 설정을 검증할 때는 `@WebMvcTest`를 우선한다.
- Controller 테스트에서 실제 DB나 실제 Service를 호출하지 않는다.

예시 구조:

```java
@WebMvcTest(SurveyController.class)
@Import(SurveyControllerTest.MockBeans.class)
class SurveyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class MockBeans {
        @Bean
        SurveyService surveyService() {
            return Mockito.mock(SurveyService.class);
        }
    }
}
```

### Service integration

- Service 테스트는 `@SpringBootTest`로 구성한다.
- 현재 프로젝트의 H2와 실제 JPA repository를 사용해 저장·조회·수정·삭제 결과를 검증한다.
- Service와 repository는 `@Autowired`로 실제 Bean을 주입한다. repository를 Mockito mock으로 대체하지 않는다.
- Service와 repository는 실제 Bean을 주입하고, 외부 경계만 테스트 설정에서 대체한다.
- 외부 API, clock, event publisher처럼 DB 바깥의 협력 객체를 대체해야 하면 `@TestConfiguration`에서 `Mockito.mock(...)`을 생성한다. 이 경우에도 DB 통신은 실제로 수행한다.
- 각 테스트는 데이터를 독립적으로 정리한다. 현재처럼 `deleteAll()` 또는 transaction rollback을 사용하며, FK가 있으면 의존 데이터부터 정리한다.

## Required behavioral coverage

### Core domain/application

- 성공 결과와 핵심 도메인 규칙을 검증한다.
- 필수 입력, 미존재 대상, 중복과 권한 오류를 현재 계약대로 고정한다.
- 외부 경계는 mock하되 public 결과와 상태 변화를 검증한다.

### API

- 실제 Controller 경로의 HTTP status, `ApiResponse<T>`, JSON field, validation과 header를 검증한다.
- 인증·인가가 필요한 API라면 `401`·`403` 응답을 검증한다.
- Service 결과가 Response DTO로 정확히 변환되는지 확인한다.

### Persistence and flow

- 실제 H2/test profile에서 저장·조회·수정·삭제 결과를 검증한다.
- transaction rollback, FK와 외부 client 실패 시 관찰 가능한 결과를 검증한다.

## TDD and execution order

- Java production code 변경은 Red → Green → Refactor 순서로 진행한다.
- Test writer는 production code를 수정하기 전에 public behavior의 실패 테스트를 작성하고 실행한다.
- RED를 확인한 뒤에만 최소 production 구현을 작성한다.
- GREEN을 확인한 뒤에만 리팩터링한다.
- 단순 테스트 추가나 기존 동작 characterization에는 실행 결과를 사실대로 보고하고, 존재하지 않는 RED를 만들어내지 않는다.

## Assertion rules

- HTTP status만 확인하지 말고 JSON field, content type, body absence, 저장 상태, 권한, transaction 결과를 함께 확인한다.
- Mockito 호출 횟수만으로 테스트를 완성하지 않는다.
- private method, field 값 직접 조작, 구현 순서에 결합된 검증은 피한다.
- 성공·입력 오류·미존재·권한 오류·핵심 도메인 실패를 현재 계약에 맞게 최소 조합으로 고정한다.

## Prohibited tools

- RestAssured, Kotest, MockK, `@MockBean`을 새로 도입하지 않는다. `@MockitoBean`은 현재 Spring Boot 4 테스트에서 허용한다.
- Testcontainers, 외부 DB, 외부 API는 실제 요구사항과 실행 환경이 확인된 경우에만 별도 통합 테스트로 추가한다.

## Verification

```bash
./gradlew test --no-daemon
./gradlew clean check --no-daemon
```

실행하지 않은 테스트는 통과로 보고하지 않는다. 실패, 통과, 미검증 항목을 분리해 보고한다.
