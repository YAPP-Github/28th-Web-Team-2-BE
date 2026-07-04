package com.looky.survey.application;

import com.looky.submission.application.SubmissionRepository;
import com.looky.survey.domain.ResultStatus;
import org.springframework.stereotype.Component;

@Component
public class ResultStatusResolver {

    private final SubmissionRepository submissionRepository;

    public ResultStatusResolver(SubmissionRepository submissionRepository) {
        this.submissionRepository = submissionRepository;
    }

    public ResultStatus resolve(SurveyRecord survey) {
        if (isTerminalStatus(survey.resultStatus())) {
            return survey.resultStatus();
        }

        if (!submissionRepository.existsCompletedSelfSubmission(survey.id())) {
            return ResultStatus.WAITING_SELF_RESPONSE;
        }
        if (submissionRepository.countCompletedPeerSubmissions(survey.id()) >= survey.requiredPeerSubmissionCount()) {
            return ResultStatus.GENERATING;
        }
        return ResultStatus.COLLECTING_PEER_RESPONSES;
    }

    private boolean isTerminalStatus(ResultStatus resultStatus) {
        return resultStatus == ResultStatus.GENERATING
                || resultStatus == ResultStatus.READY
                || resultStatus == ResultStatus.FAILED
                || resultStatus == ResultStatus.EXPIRED;
    }
}
