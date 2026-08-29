# Issue Tracker: GitHub

현재 issue tracker는 GitHub repository `YAPP-Github/28th-Web-Team-2-BE`다. Issue·PR·label을 읽을 때는 저장소의 실제 템플릿과 원격 상태를 기준으로 한다.

## 읽기

```
gh issue view <number> --comments
gh pr view <number> --comments
gh pr diff <number>
gh label list --limit 1000
```

Issue 본문만 보고 요구사항을 보완하지 않는다. 관련 PR, 코드, 테스트, 설계 문서와 대조하고 미확인 사항은 질문 또는 comment로 구분한다.

## 템플릿과 label

- Issue form은 `.github/ISSUE_TEMPLATE/`에서 확인한다.
- PR 형식은 `.github/PULL_REQUEST_TEMPLATE.md`를 따른다.
- 현재 확인된 type label은 `bug`, `documentation`, `enhancement` 등이다.
- triage 상태 label은 현재 원격에 없으므로 comment와 작업 기록으로 상태를 남긴다.

## 외부 변경 경계

사용자가 명시적으로 승인하지 않은 Issue 생성·수정, label 변경, comment 작성, PR 생성·수정은 하지 않는다. branch 생성과 Issue-linked branch 생성도 별도 변경이다.

`PRs as a request surface: no.` 외부 PR을 신규 기능 요청으로 자동 triage하지 않는다.

## Issue와 코드의 우선순위

Issue·문서는 요구사항의 참고 자료다. 현재 API 계약, persistence schema, 상태 전이, 보안 동작은 실행 가능한 코드와 테스트로 확인한다. 서로 다르면 불일치를 보고하고 임의의 기능을 추가하지 않는다.
