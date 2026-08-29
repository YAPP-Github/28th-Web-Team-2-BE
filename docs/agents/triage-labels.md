# Triage Label Mapping

이 저장소의 GitHub label과 agent triage 역할을 구분한다. 아래 목록은 현재 원격에서 읽은 label 기준이며, label을 자동 생성하지 않는다.

| 목적 | 현재 label | 사용 방식 |
| --- | --- | --- |
| 결함 | `bug` | 재현 가능한 제품 오류 |
| 문서 | `documentation` | 문서 추가·수정 |
| 기능 요청 | `enhancement` | 확인된 기능 범위 |
| 추가 정보 요청 | `question` | 질문이 필요한 Issue에 한정 |
| 해결하지 않음 | `wontfix` | 유지보수 결정이 확인된 경우 |
| 중복 | `duplicate` | 동일 Issue가 이미 있는 경우 |
| 잘못된 요청 | `invalid` | 범위·근거가 성립하지 않는 경우 |

다음 canonical triage state label은 현재 원격에 없다.

- `needs-triage`
- `needs-info`
- `ready-for-agent`
- `ready-for-human`

따라서 이 상태를 임의로 `help wanted`나 다른 label로 바꾸지 않는다. 필요한 경우 Issue comment에 `상태`, `근거`, `다음 확인`, `차단 조건`을 기록한다. 원격 label 생성·변경은 사용자 승인이 있어야 한다.
