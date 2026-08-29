# Domain Documentation Rules

agent가 Looky 기능을 다룰 때는 다음 순서로 제품 의미와 구현 상태를 확인한다.

## 읽는 순서

1. [`CONTEXT.md`](../../CONTEXT.md)에서 용어와 금지된 해석을 읽는다.
2. [`docs/ARCHITECTURE.md`](../ARCHITECTURE.md)에서 모듈·계층 경계를 읽는다.
3. 관련 설계 문서와 handoff를 읽는다.
4. 현재 source, migration, configuration, test를 읽어 구현 여부를 확인한다.

## 용어 규칙

- `SELF`, `PEER`, `surveyCode`, `ResultStatus`, `ResultQuadrantType`처럼 코드 식별자는 그대로 쓴다.
- 결과를 의료·심리 진단으로 표현하지 않는다.
- 설계 문서에만 있는 기능을 현재 기능이라고 쓰지 않는다.
- 상태, snapshot, retry 단위를 서로 바꾸어 쓰지 않는다.
- 원문 답변, AI reasoning, 내부 adjective extraction을 공개 결과와 동일하게 취급하지 않는다.

## 문서 변경

도메인 용어가 안정적으로 확인된 경우에만 `CONTEXT.md`를 수정한다. 새 용어를 추가할 때는 실제 코드·API·설계 문서에서 근거를 찾고, 기존 용어와 충돌하면 먼저 충돌을 기록한다.
