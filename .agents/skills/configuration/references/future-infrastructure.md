# 향후 인프라 참고

local/test는 H2, prod는 MySQL을 사용한다. 현재 활성 설정과 의존성을 먼저 확인한다.

- MySQL 설정 변경 시 driver, dialect, Flyway migration과 환경변수 계약을 함께 검토한다.
- Redis 캐시와 분산 락은 트래픽·동시성 요구가 측정되고 현재 모듈 경계에 맞는 설계가 승인된 뒤 도입한다.
- PostgreSQL, PostGIS, Hibernate Spatial, JTS는 이 프로젝트의 현재 대상이 아니다.
