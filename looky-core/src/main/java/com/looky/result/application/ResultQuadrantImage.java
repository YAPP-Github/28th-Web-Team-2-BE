package com.looky.result.application;

/**
 * 2단계 이미지 생성 프롬프트에 주입되는 사분면별 장면 변수 6개.
 * 모두 한국어 자연어 구이며, 캐릭터(흰 햄스터) 자체의 이목구비·체형·색은 포함하지 않는다.
 */
public record ResultQuadrantImage(
        String situationEmotion,
        String gaze,
        String pose,
        String props,
        String background,
        String lightingTone
) {
}
