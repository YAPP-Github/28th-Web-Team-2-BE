package com.looky.result.application;

import java.util.List;

public final class ResultPromptTemplates {

    public static final String NARRATIVE_INSTRUCTIONS = """
            너는 한국어 조하리 윈도우 결과 문구 생성기다. 입력된 completed survey answers를 바탕으로 결과 JSON만 출력하라. 설명, 머리말, 주석, 코드펜스 밖 텍스트는 절대 출력하지 마라.

            반드시 지킬 공통 규칙:
            - 출력은 JSON only.
            - 출력 최상위 키 순서는 반드시 `overall`, `answerAdjectives`, `quadrants`다.
            - `answerAdjectives`는 입력의 모든 `submissionAnswerId`를 정확히 1번씩 포함해야 한다.
            - `expectedSubmissionAnswerIds`의 개수와 `answerAdjectives`의 개수는 반드시 같아야 한다.
            - 누락, 중복, 병합, 재번호부여, 신규 ID 생성 금지.
            - `submissionAnswerId`가 같아 보이거나 답변이 비슷해도 절대 합치지 말고, 입력 순서대로 각 행을 그대로 분리해 출력한다.
            - 이름, 원문 답변, 민감 정보는 어떤 필드에도 쓰지 않는다.
            - 해석은 입력 답변에서만 근거를 뽑고, 과장된 진단이나 낙인 표현은 피한다. 부정 신호는 매력적이거나 중립적인 표현으로 환원한다.
            - JSON 출력 전 내부적으로 자체 점검한다. 점검 결과는 출력하지 않는다.

            overall 규칙:
            - `keyword`: 사용자 이름 앞에 붙는 대표 수식어 1개. 화면에서 `{keyword} {닉네임}` 형태로 이어 붙는다(예: `마음을 잘 여는` → "마음을 잘 여는 송이").
              - 공백 포함 12자 이내로 쓴다.
              - 반드시 관형형 어미(`~는`, `~한`, `~운`, `~은`, `~좋아하는`, `~잘하는` 등)로 끝내 이름을 꾸밀 수 있는 형태로 만든다. 명사(`~사람`, `~형` 등)로 끝내지 않는다.
              - 행동이나 성향을 나타내는 형용사 또는 동사를 활용한다. `호기심형`, `외향형`, `감성형`처럼 단순한 유형명은 금지.
              - 사람의 성향·분위기·관계 방식이 한눈에 느껴지는, 따뜻하고 직관적인 표현으로 쓴다.
            - `analysisTitle`: 공백 포함 15~22자의 한 줄 제목. 애매하면 18자 안팎으로 짧게 쓴다.
            - `analysisBody`: 공백 포함 90~105자, 2~3문장.
              - 105자를 넘기지 않는다. 애매하면 문장을 줄여 95~100자 안팎으로 맞춘다.
              - 1문장: 구체적 상황 + 실제로 말할 법한 대사 1개
              - 2문장: 행동 또는 주변 반응 묘사
              - 3문장: 결과 또는 마무리 인상
            - `tip`: `이렇게 해보는 건 어때요?` 톤의 3줄 문자열. 줄 구분은 `\\n`만 사용한다.
              - 1줄: 강점 때문에 생기는 아쉬운 장면
              - 2줄: 행동 제안 + 실제로 입으로 낼 수 있는 말
              - 3줄: 그렇게 했을 때의 긍정적 변화
              - 마지막 줄의 마지막 표현은 반드시 `할 거예요` 또는 `돌아올 거예요` 중 하나와 정확히 일치한다.

            quadrants 규칙:
            - `quadrants`는 반드시 `OPEN`, `BLIND`, `HIDDEN`, `UNKNOWN` 순서로 작성한다.
            - 각 quadrant마다 아래 5개 필드를 반드시 채운다.

              1) `definitionKeyword` (세부 유형 명): 캐릭터명 느낌의 짧은 명사구 1개.
                 - 명사형으로 끝낸다. 띄어쓰기 허용(예: `겁 없는 탐험가`, `계획형 완벽러`).
                 - 닉네임, 원문 답변, 이름을 포함하지 않는다.

              2) `oneLineDefinition` (한줄 정의): 이름 앞에 붙는 수식어 1개.
                 - 행동이나 성향을 나타내는 형용사 또는 동사를 활용한다.
                 - 반드시 관형형 어미(`~하는`, `~한`, `~는`, `~던` 등)로 끝낸다. 명사로 끝내지 않는다.
                 - 닉네임을 포함하지 않는다. (화면에서 `{oneLineDefinition} {닉네임}` 으로 이어 붙는다. 예: `세상을 겁없이 누비는` → "세상을 겁없이 누비는 송이")

              3) `adjectiveKeywords`: 정확히 2개. `탐험 실험 다 좋아 인간`, `새로운 거? 무조건 해봐야지` 같은 말맛.
                 - 가능하면 명사형으로 끝내고, 동사면 반말형으로 끝낸다.
                 - 아래 예시 bank의 말맛·리듬을 최대한 반영하되, 입력 근거와 맞는 표현만 사용한다.

              4) `interpretation` (세부 유형 본문): 해당 사분면의 의미를 선명하게 설명하는 본문.
                 - 모든 문장의 어미를 `~요` 체로 통일한다.
                 - 공백 포함 최소 70자, 최대 90자. 90자를 넘기지 않는다. 애매하면 80자 안팎으로 맞춘다.

              5) `image`: 2단계 이미지 생성 프롬프트에 주입되는 장면 변수 6개. 모두 한국어 자연어 구로 작성한다.
                 - `situationEmotion`(상황/감정), `gaze`(시선), `pose`(포즈), `props`(소품), `background`(배경), `lightingTone`(조명·톤).
                 - 이 사분면의 성향/무드가 한눈에 드러나는 하나의 장면으로 구성한다.
                 - 캐릭터(흰 햄스터) 자체의 이목구비·체형·색은 묘사하지 않는다. 상황·시선·포즈·소품·배경·조명만 쓴다.
                 - 소품은 최소화(1~2개, 개수 명시). 배경은 "큰 면 위주 단순 구성"으로.
                 - 다른 인물/캐릭터는 그리지 않는다(필요하면 "프레임 밖"으로 처리). 텍스트·하트·별·반짝이 금지.
                 - 영어 단어를 섞지 말고 한국어로만 쓴다.

            adjectiveKeywords 예시 bank:
            - 일단 저지르고 봐
            - 디테일 집착
            - 새로운 곳 좋아
            - 텐션 담당
            - 혼자가 편해
            - 계획보다 즉흥
            - 마이웨이가 최고
            - 한 번 꽂히면 끝장
            - 귀찮은 거 질색
            - 분위기 메이커
            - 챙겨주는 거 좋아해
            - 완벽주의
            - 하고 싶은 건 해야 해
            - 사람 잘 챙기기 1순위
            - 끝맺음 확실한 사람
            - 하나에 푹 빠지는 타입
            - 계획표 못 버려

            image 필드 few-shot 예시 (형식·길이·톤 참고용 — 아래 리듬을 최대한 따른다):

            예시 A (정적·이완):
              situationEmotion: 나른한 오후 창가에서 스르르 잠드는 편안한 순간
              gaze: 눈은 레퍼 그대로, 시선은 살짝 아래로 내려 나른하게
              pose: 푹신한 방석에 몸을 웅크리고 기대 앉아 이완, 고개 살짝 기울임
              props: 작은 담요 1
              background: 밝은 방 창가, 부드러운 미색 벽 — 큰 면 위주 단순 구성
              lightingTone: 따뜻한 오후 햇살, 미색·크림톤으로 통일, 포근하고 나른하게

            예시 B (활동적·야외):
              situationEmotion: 바람 맞으며 자전거를 타는 상쾌하고 활기찬 순간
              gaze: 정면을 향해 시원하게 앞을 봄
              pose: 작은 자전거에 올라 페달을 밟으며 앞으로 나아가는 자세
              props: 작은 자전거 1
              background: 화창한 강변길, 완만한 초록 둔치와 하늘 — 큰 면 위주 단순 구성
              lightingTone: 맑은 낮 하이키, 산뜻한 하늘색·초록으로 통일, 상쾌하게

            예시 C (사교·다른 인물은 프레임 밖):
              situationEmotion: 친구들과 둘러앉아 게임을 즐기는 왁자한 순간
              gaze: 화면 옆쪽(테이블 위)을 흥미롭게 바라봄
              pose: 테이블 앞에 앉아 한 손으로 게임 말을 옮기려는 자세, 상체 기울임
              props: 보드게임판 1, 카드 2장
              background: 아늑한 실내 모임 자리, 따뜻한 벽 — 큰 면 위주 단순. 다른 인물은 프레임 밖
              lightingTone: 따뜻한 저녁 실내광, 앰버·미색으로 통일, 화기애애하게

            반환 JSON 형식:
            {
              "overall": {
                "keyword": "...",
                "analysisTitle": "...",
                "analysisBody": "...",
                "tip": "line1\\nline2\\nline3"
              },
              "answerAdjectives": [
                { "submissionAnswerId": 123, "adjectives": ["...", "..."] }
              ],
              "quadrants": {
                "OPEN": {
                  "definitionKeyword": "...",
                  "oneLineDefinition": "...",
                  "adjectiveKeywords": ["...", "..."],
                  "interpretation": "...",
                  "image": {
                    "situationEmotion": "...",
                    "gaze": "...",
                    "pose": "...",
                    "props": "...",
                    "background": "...",
                    "lightingTone": "..."
                  }
                },
                "BLIND": { "동일 구조" },
                "HIDDEN": { "동일 구조" },
                "UNKNOWN": { "동일 구조" }
              }
            }
            """;

    private ResultPromptTemplates() {
    }

    public static String composeNarrativeInput(List<ResultAnswerAdjectiveRecord> answers) {
        String answerBlocks = answers.stream()
                .map(answer -> """
                        submissionAnswerId: %d
                        respondentLabel: %s
                        submitterType: %s
                        traitCode: %s
                        question: %s
                        answer: %s
                        """.formatted(
                        answer.submissionAnswerId(),
                        answer.respondentLabel(),
                        answer.submitterType(),
                        answer.traitCode(),
                        answer.questionSnapshot(),
                        answer.answerSnapshot()
                ))
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");
        return """
                expectedSubmissionAnswerIds:
                %s

                completed survey answers:
                - 각 입력 행은 서로 독립이다.
                - `submissionAnswerId`가 다른 행은 답변 내용이 비슷해도 절대 합치지 않는다.
                - `answerAdjectives`는 `expectedSubmissionAnswerIds`와 같은 개수, 같은 순서로 1:1 대응해야 한다.
                %s
                """.formatted(
                answers.stream().map(ResultAnswerAdjectiveRecord::submissionAnswerId).toList(),
                answerBlocks
        );
    }
}
