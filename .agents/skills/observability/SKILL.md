---
name: observability
description: 요청 로그와 결과 생성 운영 로그의 민감정보 노출 및 관찰 가능성을 추가하거나 검토할 때 사용합니다.
---

# 관측성

## 현재 계약

- 현재 프로젝트의 logging 설정과 `ResultGenerationService` 로그 형식을 먼저 재사용한다.
- 별도 Actuator·Prometheus endpoint는 현재 build에 없으므로 요구사항과 의존성 추가 승인이 없으면 만들지 않는다.
- 기존 MDC·request 식별자 처리가 있다면 새 필터로 중복 구현하지 않는다.

## 변경 규칙

1. 로그에 token, password, AWS key, OpenAI key, presigned URL query와 raw provider response를 남기지 않는다.
2. 새 metric은 운영 판단에 필요한 이름·단위와 수집 경로가 확인될 때만 추가한다.
3. 오류 원인은 추적 가능하게 남기되 외부 credential과 내부 인프라 세부 정보는 숨긴다.
4. API 노출 변경은 `looky-api`의 예외 처리·보안 테스트와 함께 검토한다.

```bash
./gradlew test --no-daemon
./gradlew check --no-daemon
```
