# Looky Git Convention

이 문서는 `YAPP-Github/28th-Web-Team-2-BE` 저장소의 Issue·Branch·Commit·Pull Request 기준이다. Git 상태를 바꾸는 작업은 현재 작업 트리를 먼저 확인한다.

## 1. 기본 흐름

```
Issue 확인 또는 생성
→ branch
→ 작은 변경과 검증
→ read-only review
→ PR
→ required approval
→ merge
```

Issue, branch 생성, commit, push, PR, merge, deploy는 각각 별도 승인 범위다.

## 2. 작업 트리 보호

- 작업 시작 전 `git status --short`와 현재 branch/upstream을 확인한다.
- dirty 파일은 사용자 작업으로 간주하고 덮어쓰지 않는다.
- stash, reset, clean, checkout, branch 생성은 별도 승인이 없으면 실행하지 않는다.
- 관련 없는 변경을 commit에 포함하지 않는다.
- 원본 설계·문서와 현재 코드가 다르면 차이를 남기고 임의로 맞추지 않는다.

## 3. Branch

Issue 번호가 있을 때 다음 형식을 사용한다.

```
feat/{issue-number}-{kebab-case-summary}
fix/{issue-number}-{kebab-case-summary}
chore/{issue-number}-{kebab-case-summary}
```

`feat/` branch에서 `fix:` commit을 만드는 것처럼 branch prefix와 commit type은 독립적이다. Issue 번호가 없는 작업은 저장소 상태를 확인한 뒤 적절한 이름을 별도로 정한다.

## 4. Commit

형식은 다음과 같다.

```
<type>: <변경 요약>
```

변경 요약은 50자 이내로 쓰고 commit message에 Issue 번호를 넣지 않는다.

| Type | 용도 |
| --- | --- |
| `feat` | 새 기능 |
| `fix` | 버그 수정 |
| `refactor` | 동작 변경 없는 구조 개선 |
| `docs` | 문서 |
| `test` | 테스트 |
| `chore` | 빌드·설정·기타 |

## 5. Pull Request

PR에는 다음을 포함한다.

- 변경 내용과 변경 이유
- 관련 Issue와 `closes #번호` 여부
- 테스트·검증 명령과 결과
- 실패하거나 미검증인 항목
- 범위 밖의 후속 작업

문서 변경 PR이라도 링크·예시·코드와의 불일치를 확인한다. PR 생성 전 current diff, branch, CI workflow, 관련 Issue, 보안·API 계약을 read-only로 검토한다.

## 6. Issue와 label

현재 원격에서 확인된 label은 `bug`, `documentation`, `duplicate`, `enhancement`, `good first issue`, `help wanted`, `invalid`, `question`, `wontfix`다.

`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human` 같은 상태 label은 현재 원격에 없으므로 임의로 만들거나 다른 label로 조용히 치환하지 않는다. 필요한 triage 상태는 Issue comment와 작업 기록에 명시한다.

## 7. 외부 변경 금지

사용자가 명시하지 않은 다음 작업은 수행하지 않는다.

- commit, push, PR 생성·수정
- Issue 생성·수정·label 변경
- branch 생성·checkout
- merge, release, deploy
