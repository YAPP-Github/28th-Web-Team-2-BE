package com.looky.result.application;

final class ResultImagePromptComposer {

    private ResultImagePromptComposer() {
    }

    static String compose(ResultQuadrantRecord quadrant) {
        ResultQuadrantImage image = quadrant.image();
        return """
                [캐릭터 — 절대 동결 / DO NOT ALTER]
                Reference 이미지 = 이 햄스터의 디자인 기준(character sheet). 이목구비·비율·색·재질을 재해석하지 말고 100%% 동일하게 재현.
                눈: 레퍼의 크기·형태·간격·위치 그대로. 유광 블랙. (크게/반짝/변형 금지)
                코: 작은 분홍. 귀: 위치·크기·안쪽 핑크 유지.
                두상/얼굴 비율, 뺨 둥근 정도 유지. 체형: 둥근 몸, 손가락 없는 짧은 팔, 짧은 다리. 흰색 무광.
                입: 검정 윤곽선 없이 안쪽이 분홍인 벌린 입 (항상 이 형태, 검정 라인 두르지 말 것).
                바꾸는 건 오직 포즈·시선·소품·배경뿐. 얼굴 구조는 레퍼 그대로.

                [프레이밍 — 고정]
                세로 포트레이트. 캐릭터 중앙에 크게, 약간 여백(하단 라벨 자리). 이목구비 중심 세로 ~50%%.

                [색/스타일 — 고정]
                중채도 발랄+차분 톤, 무드에 맞춰 팔레트 통일. 부드러운 3D 렌더. 귀엽지만 담백.

                [제약 — 고정]
                과한 파스텔 도배 금지. 하트·별·반짝이·낙서 금지. 눈·입 형태 변경 금지. 벌린 입에 검정 라인 금지.
                다른 인물·캐릭터 그리지 말 것. 배경 복잡·디테일 과다 금지(군중·잡동사니 없음). 명시 안 된 소품 금지. 텍스트·워터마크·테두리 금지.

                [이번 카드 — 변수]
                상황/감정: %s
                시선: %s
                포즈: %s
                소품: %s
                배경: %s
                조명·톤: %s
                """.formatted(
                image.situationEmotion(),
                image.gaze(),
                image.pose(),
                image.props(),
                image.background(),
                image.lightingTone()
        );
    }
}
