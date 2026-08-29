package com.looky.api.survey.dto;

import com.looky.result.domain.ResultGenerationPhase;
import com.looky.survey.application.dto.SurveyStatusResult;
import com.looky.survey.domain.ResultStatus;
import com.looky.survey.domain.SurveyStatus;

import java.time.OffsetDateTime;

public record SurveyStatusResponse(
        String surveyCode,
        String userNickname,
        SurveyStatus surveyStatus,
        ResultStatus resultStatus,
        ResultGenerationPhase generationPhase,
        boolean selfSubmitted,
        long peerSubmissionCount,
        int requiredPeerSubmissionCount,
        OffsetDateTime resultAvailableAt,
        long remainingSecondsToResultOpen,
        String shareUrl,
        String resultUrl
) {
    public static SurveyStatusResponse from(SurveyStatusResult result) {
        String resultUrl = null;
        if (result.resultStatus() == ResultStatus.READY) {
            resultUrl = "https://looky.my/" + result.surveyCode() + "/result";
        }
        return new SurveyStatusResponse(
                result.surveyCode(),
                result.userNickname(),
                result.surveyStatus(),
                result.resultStatus(),
                result.generationPhase(),
                result.selfSubmitted(),
                result.peerSubmissionCount(),
                result.requiredPeerSubmissionCount(),
                result.resultAvailableAt(),
                result.remainingSecondsToResultOpen(),
                "https://looky.my/" + result.surveyCode(),
                resultUrl
        );
    }
}
