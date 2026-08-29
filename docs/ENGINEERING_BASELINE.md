# Looky Engineering Baseline

이 문서는 `looky-server`의 현재 기술 기준, 환경 경계, 검증 방법을 모은다. 설계 문서의 제안은 실제 코드·설정·테스트와 대조한다.

## 1. 먼저 읽을 문서

| 작업 | 먼저 읽을 문서 |
| --- | --- |
| 제품 용어·범위 | `CONTEXT.md` |
| 모듈·계층·의존성 | `docs/ARCHITECTURE.md` |
| Java·API·테스트 수정 | `docs/CODE_CONVENTION.md` |
| Issue·Branch·Commit·PR | `docs/GIT_CONVENTION.md` |
| 결과 생성 설계 | `docs/superpowers/specs/`의 관련 문서 |
| 운영 환경 | `docs/deployment/production-env.md` |

## 2. 기술 기준

| 영역 | 기준 |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4.1.0 |
| Build | Gradle Groovy DSL |
| API | Spring Web MVC REST |
| Persistence | Spring Data JPA, Flyway |
| Database | local/test는 H2 MySQL 호환 모드, prod는 MySQL |
| Object storage | private S3 |
| AI | infrastructure의 공식 OpenAI Java SDK adapter |
| Test | JUnit Jupiter, AssertJ, Mockito, MockMvc, Spring Boot Test |

PostgreSQL, PostGIS, Redis distributed lock, Firebase, Spring AI는 현재 활성 기술로 가정하지 않는다. 필요성이 확인되기 전에는 의존성과 운영 문서를 추가하지 않는다.

## 3. 환경과 설정

### 기본 설정

`looky-api/src/main/resources/application.yaml`에서 결과 생성의 공통 기본값을 관리한다.

- 결과 오픈 지연: `looky.survey.result-open-delay`
- 생성 주기: `looky.result-generation.fixed-delay`
- 최대 시도 횟수: `looky.result-generation.max-attempts`
- narrative model: `looky.result-generation.narrative-model`
- image model: `looky.result-generation.image-model`
- image quality: `looky.result-generation.image-quality`
- presigned URL TTL: `looky.result-generation.presigned-url-ttl`

### local

`application-local.yaml`은 H2의 MySQL 호환 모드와 개발용 S3 bucket 설정을 사용한다. local 설정은 운영 credential을 포함하지 않는다.

### prod

`application-prod.yaml`은 다음 값을 환경변수로 받는다.

- `DB_URL`
- `DB_DRIVER_CLASS_NAME`
- `DB_USERNAME`
- `DB_PASSWORD`
- `LOOKY_RESULT_S3_BUCKET`
- `AWS_REGION`

비밀값과 AWS credential은 저장소 파일·Issue·로그·문서 예시에 기록하지 않는다.

## 4. 설문·결과 검증 기준

- 설문 생성, 응답 시작, 답변 제출, 상태 조회, 결과 조회 계약을 관련 API 테스트로 확인한다.
- 결과 생성은 `SELF` 1건과 required `PEER` 응답 수를 충족하는지 확인한다.
- 결과 상태는 `WAITING_SELF_RESPONSE`, `COLLECTING_PEER_RESPONSES`, `WAITING_RESULT_OPEN_TIME`, `GENERATING`, `READY`, `FAILED`, `EXPIRED`를 구분한다.
- 결과는 네 사분면의 narrative와 image work가 모두 완료된 경우에만 `READY`로 만든다.
- 실패한 사분면만 재시도하고, 최대 시도 횟수를 넘기면 결과를 `FAILED`로 만든다.
- private S3 object는 조회 시 presigned URL로 변환하며 영구 public URL을 반환하지 않는다.

## 5. 로그와 민감정보

운영 로그에는 survey ID, survey code, 작업 유형, 사분면, attempt count, 모델명, token usage처럼 운영에 필요한 최소 정보만 남긴다.

- 원문 질문·답변을 로그에 남기지 않는다.
- API key, AWS credential, cookie, presigned URL query를 로그나 문서에 남기지 않는다.
- 생성 prompt·AI response를 기록하는 현재 로컬/디버그 경로는 운영 공유 전에 redaction 필요성을 검토한다.
- 오류 메시지에서 S3 bucket, provider credential, 내부 stack detail을 외부 API로 노출하지 않는다.

## 6. CI/CD 경계

- CI는 `./gradlew clean check :looky-api:bootJar --no-daemon`을 기준으로 한다.
- CI 산출물은 `looky-api/build/libs/app.jar` 형태로 전달한다.
- 기존 `deploy.yml`과 opt-in `cd.yml`은 서로 다른 배포 경로이므로 둘을 동시에 활성화하기 전에 중복 배포 여부를 확인한다.
- CD workflow의 성공은 실제 EC2 health, DNS, 사용자 트래픽, 데이터 정합성을 증명하지 않는다.
- AWS role, ECR repository, EC2 instance, SSM document는 저장소 설정이 아니라 배포 환경에서 확인한다.

## 7. 검증 명령

```
./gradlew projects --no-daemon
./gradlew test --no-daemon
./gradlew :looky-api:bootJar --no-daemon
git diff --check
```

설정 파일을 변경한 경우에는 GitHub YAML, Codex TOML/JSON, hook self-test도 별도로 실행한다. 전체 테스트가 실패하면 compile, test, packaging, external environment 단계를 나눠 결과를 보고한다.

`.gitignore`로 제외된 local QA·prompt preview 파일이 현재 checkout에 존재하면 Gradle이 이를 테스트 소스로 발견할 수 있다. 이 파일들은 CI에 포함된 추적 기준선이 아니며, 별도 debug profile 설정이 없을 때의 실패는 production 계약이나 CI 테스트 실패와 분리해서 보고한다.

Flyway migration은 공통 SQL을 `db/migration/common`에 두고 DB별 SQL을 `db/migration/{vendor}`에 둔다. 운영 MySQL V6는 기존 `UPDATE ... JOIN` 문법과 checksum을 유지하고, local H2는 같은 동작의 subquery V6를 사용한다. migration 경로를 바꾸더라도 버전·설명·checksum을 보존하며, `FlywayMigrationIntegrationTest`로 질문 seed와 character pack asset을 함께 확인한다.
