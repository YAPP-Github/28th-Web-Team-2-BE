---
name: configuration
description: Spring profile, 환경변수, MySQL/H2, AWS S3와 외부 API 설정을 변경하거나 검증할 때 현재 저장소 규칙을 적용합니다.
---

# 설정

## 원칙

- 공통 기본값은 `application.yaml`, 운영 전용 값은 `application-prod.yaml`에 둔다.
- 실제 비밀값과 암호문을 저장소에 기록하지 않는다.
- 운영 비밀값은 `application-prod.yaml`에 평문으로 기록하지 않고 환경변수로 주입한다.
- local/test는 H2 프로필과 fixture를 사용하고, prod는 MySQL 환경변수를 사용한다.
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `OPENAI_API_KEY`, `LOOKY_RESULT_S3_BUCKET`, `AWS_REGION`의 실제 필요 여부를 현재 `application-*.yaml`과 함께 확인한다.
- S3와 외부 API 설정 변경은 local/test 기동을 깨뜨리지 않도록 profile 경계를 확인한다.

## 설정 변경 확인

1. `@ConfigurationProperties`가 기존 키와 일치하는지 확인한다.
2. 운영 필수값 때문에 local/test 기동이 깨지지 않는지 확인한다.
3. 공개 endpoint와 상세 health 노출 범위를 보안 테스트로 고정한다.
4. 미래 DB·캐시 방침은 [향후 인프라](references/future-infrastructure.md)를 참고하되 활성 의존성을 추가하지 않는다.

```bash
./gradlew check --no-daemon
```
