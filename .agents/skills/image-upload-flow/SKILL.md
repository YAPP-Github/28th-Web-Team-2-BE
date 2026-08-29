---
name: image-upload-flow
description: 설문 결과 이미지 생성·S3 저장·presigned URL 흐름을 구현하거나 검증할 때 현재 looky 계약을 적용합니다.
---

# 결과 이미지 흐름

## 현재 경계

- `looky-core`의 `ResultImageClient`, `ResultImageStorage`, `ResultUrlSigner` 계약을 먼저 확인한다.
- `looky-infrastructure`가 OpenAI 이미지 생성, S3 업로드와 presigned GET URL을 구현한다.
- `looky-api`는 결과 조회 응답의 `imageUrl`만 노출하며, 존재하지 않는 `/api/images` 업로드 endpoint를 임의로 추가하지 않는다.

## 현재 계약

- 결과 이미지 생성은 `ResultGenerationService`의 기존 retry·상태 전이를 따른다.
- S3 object key와 presigned URL은 기존 `S3ResultImageStorage`, `S3ResultUrlSigner` 구현과 설정을 재사용한다.
- `looky.result-generation.s3.bucket`, `looky.result-generation.s3.region`, `presigned-url-ttl`과 OpenAI 설정은 local/test/prod profile을 함께 확인한다.
- 이미지 생성 실패는 내부 credential, presigned URL query와 raw provider response를 로그나 API 응답에 남기지 않는다.

## 검증

- 단위 테스트: prompt 입력, 이미지 client 응답, 실패·retry와 상태 전이
- persistence 테스트: `image_json`, S3 object key와 결과 재조회
- API 통합 테스트: 결과 응답의 image URL과 공개 계약

```bash
./gradlew :looky-core:test --tests '*Result*Test' --no-daemon
./gradlew :looky-infrastructure:test --tests '*Image*Test' --no-daemon
```
