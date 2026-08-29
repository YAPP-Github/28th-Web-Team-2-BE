package com.looky.survey.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.characterpack.application.CharacterPackSnapshot;
import com.looky.common.exception.ErrorCode;
import com.looky.common.exception.LookyException;
import com.looky.question.application.QuestionRecord;
import com.looky.question.application.QuestionRepository;
import com.looky.result.application.ResultRecord;
import com.looky.result.application.ResultQuadrants;
import com.looky.result.application.ResultRepository;
import com.looky.result.domain.ResultGenerationPhase;
import com.looky.submission.application.SubmissionRecord;
import com.looky.submission.application.SubmissionRepository;
import com.looky.submission.domain.SubmitterType;
import com.looky.survey.application.dto.CreateSurveyCommand;
import com.looky.survey.application.dto.SubmissionCompletedResult;
import com.looky.survey.application.dto.SubmissionStartedResult;
import com.looky.survey.application.dto.SubmitAnswersCommand;
import com.looky.survey.application.dto.SurveyCreatedResult;
import com.looky.survey.application.dto.SurveyStatusResult;
import com.looky.survey.domain.ResultStatus;
import com.looky.survey.domain.SurveyStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

@Service
@Slf4j
public class SurveyCommandService implements SurveyService {

    private static final int REQUIRED_PEER_SUBMISSION_COUNT = 3;
    private static final int CODE_LENGTH = 6;
    private static final int MAX_CODE_GENERATION_ATTEMPTS = 10;
    private static final char[] CODE_ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray();

    private final SurveyRepository surveyRepository;
    private final QuestionPicker questionPicker;
    private final SubmissionRepository submissionRepository;
    private final CharacterPackRepository characterPackRepository;
    private final Clock clock;
    private final SurveyPolicy surveyPolicy;
    private final ResultStatusResolver resultStatusResolver;
    private final ResultRepository resultRepository;
    private final SecureRandom random = new SecureRandom();

    public SurveyCommandService(
            SurveyRepository surveyRepository,
            QuestionRepository questionRepository,
            SubmissionRepository submissionRepository,
            CharacterPackRepository characterPackRepository,
            Clock clock,
            SurveyPolicy surveyPolicy,
            ResultStatusResolver resultStatusResolver,
            ResultRepository resultRepository
    ) {
        this.surveyRepository = surveyRepository;
        this.questionPicker = new QuestionPicker(questionRepository);
        this.submissionRepository = submissionRepository;
        this.characterPackRepository = characterPackRepository;
        this.clock = clock;
        this.surveyPolicy = surveyPolicy;
        this.resultStatusResolver = resultStatusResolver;
        this.resultRepository = resultRepository;
    }

    @Override
    public SurveyCreatedResult createSurvey(CreateSurveyCommand command) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        SurveyRecord survey = saveNewSurveyWithRetry(command.userNickname(), now);
        logSurveyCreated(survey);
        return toCreatedResult(survey);
    }

    private void logSurveyCreated(SurveyRecord survey) {
        log.info(
                "survey.created surveyId={} surveyCode={} ownerNickname={} resultStatus={} surveyStatus={} requiredPeerSubmissionCount={} resultAvailableAt={} characterPackKey={} characterPackVersion={}",
                survey.id(),
                survey.surveyCode(),
                survey.userNickname(),
                survey.resultStatus(),
                survey.surveyStatus(),
                survey.requiredPeerSubmissionCount(),
                survey.resultAvailableAt(),
                survey.characterPackKey(),
                survey.characterPackVersion()
        );
    }

    private SurveyCreatedResult toCreatedResult(SurveyRecord survey) {
        return new SurveyCreatedResult(
                survey.id(),
                survey.userNickname(),
                survey.surveyCode(),
                survey.surveyStatus(),
                survey.resultStatus(),
                survey.requiredPeerSubmissionCount(),
                survey.resultAvailableAt(),
                survey.createdAt()
        );
    }

    @Override
    public SubmissionStartedResult startSubmission(String surveyCode) {
        SurveyRecord survey = findSurvey(surveyCode);
        if (!submissionRepository.existsSelfSubmission(survey.id())) {
            return startSelfSubmission(survey);
        }
        if (survey.surveyStatus() != SurveyStatus.COLLECTING) {
            throw new LookyException(ErrorCode.SURVEY_NOT_COLLECTING);
        }
        return startPeerSubmission(survey);
    }

    private SubmissionStartedResult startSelfSubmission(SurveyRecord survey) {
        SubmissionStartedResult result = submissionRepository.saveStartedSubmission(
                survey.id(),
                survey.userNickname(),
                SubmitterType.SELF,
                "SELF",
                questionsFor(survey, SubmitterType.SELF),
                OffsetDateTime.now(clock)
        );
        logSubmissionStarted(survey, result);
        return result;
    }

    private SubmissionStartedResult startPeerSubmission(SurveyRecord survey) {
        SubmissionStartedResult result = savePeerSubmissionWithRetry(
                survey,
                questionsFor(survey, SubmitterType.PEER)
        );
        logSubmissionStarted(survey, result);
        return result;
    }

    private List<QuestionRecord> questionsFor(SurveyRecord survey, SubmitterType submitterType) {
        return QuestionPersonalizer.personalize(
                survey.userNickname(),
                questionPicker.pick(submitterType)
        );
    }

    private void logSubmissionStarted(SurveyRecord survey, SubmissionStartedResult result) {
        log.info(
                "submission.started surveyId={} surveyCode={} submissionId={} submitterType={} targetNickname={} questionCount={}",
                survey.id(),
                survey.surveyCode(),
                result.submissionId(),
                result.submitterType(),
                result.targetNickname(),
                result.questions().size()
        );
    }

    @Override
    public SubmissionCompletedResult submitAnswers(Long submissionId, SubmitAnswersCommand command) {
        SubmissionRecord submission = submissionRepository.findInProgressSubmission(submissionId)
                .orElseThrow(() -> new LookyException(ErrorCode.SUBMISSION_NOT_FOUND));
        SubmissionAnswerValidator.validate(submission, command.answers());

        SubmissionCompletedResult result = submissionRepository.completeSubmission(
                submissionId,
                command.answers(),
                OffsetDateTime.now(clock)
        );
        SurveyRecord survey = findSurveyAfterCompletion(submission);
        ResultStatus resultStatus = synchronizeResultStatus(survey);
        long peerSubmissionCount = submissionRepository.countCompletedPeerSubmissions(survey.id());
        log.info(
                "submission.completed surveyId={} surveyCode={} submissionId={} submitterType={} peerSubmissionCount={} requiredPeerSubmissionCount={} resultStatus={} submittedAt={}",
                survey.id(),
                survey.surveyCode(),
                submissionId,
                submission.submitterType(),
                peerSubmissionCount,
                survey.requiredPeerSubmissionCount(),
                resultStatus,
                result.submittedAt()
        );
        return result;
    }

    private SurveyRecord findSurveyAfterCompletion(SubmissionRecord submission) {
        if (submission.submitterType() == SubmitterType.SELF) {
            surveyRepository.markCollecting(submission.surveyId());
        }
        return surveyRepository.findById(submission.surveyId())
                .orElseThrow(() -> new LookyException(ErrorCode.INTERNAL_SERVER_ERROR));
    }

    private ResultStatus synchronizeResultStatus(SurveyRecord survey) {
        ResultStatus resultStatus = resultStatusResolver.resolve(survey);
        surveyRepository.syncResultStatus(survey.id(), resultStatus);
        if (resultStatus == ResultStatus.GENERATING) {
            surveyRepository.updateGenerationPhase(survey.id(), ResultGenerationPhase.QUEUED);
        }
        return resultStatus;
    }

    @Override
    public SurveyStatusResult getSurveyStatus(String surveyCode) {
        return toSurveyStatusResult(findSurvey(surveyCode));
    }

    private SurveyStatusResult toSurveyStatusResult(SurveyRecord survey) {
        boolean selfSubmitted = submissionRepository.existsCompletedSelfSubmission(survey.id());
        long peerSubmissionCount = submissionRepository.countCompletedPeerSubmissions(survey.id());
        ResultStatus resultStatus = resultStatusResolver.resolve(survey);
        ResultGenerationPhase generationPhase = resolveGenerationPhase(survey, resultStatus);
        long remainingSeconds = remainingSeconds(survey);

        return new SurveyStatusResult(
                survey.id(),
                survey.userNickname(),
                survey.surveyStatus(),
                resultStatus,
                generationPhase,
                selfSubmitted,
                peerSubmissionCount,
                survey.requiredPeerSubmissionCount(),
                survey.resultAvailableAt(),
                remainingSeconds,
                survey.surveyCode()
        );
    }

    private long remainingSeconds(SurveyRecord survey) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        OffsetDateTime resultAvailableAt = survey.resultAvailableAt();
        Duration untilResultOpen = Duration.between(now, resultAvailableAt);
        return Math.max(0, untilResultOpen.toSeconds());
    }

    private SurveyRecord findSurvey(String surveyCode) {
        return surveyRepository.findBySurveyCode(surveyCode)
                .orElseThrow(() -> new LookyException(ErrorCode.INVALID_SURVEY_CODE));
    }

    private ResultGenerationPhase resolveGenerationPhase(SurveyRecord survey, ResultStatus resultStatus) {
        if (resultStatus != ResultStatus.GENERATING) {
            return null;
        }
        if (survey.generationPhase() != null) {
            return survey.generationPhase();
        }
        return resultRepository.findBySurveyId(survey.id())
                .map(this::inferGenerationPhase)
                .orElse(ResultGenerationPhase.QUEUED);
    }

    private ResultGenerationPhase inferGenerationPhase(ResultRecord result) {
        ResultQuadrants quadrants = result.quadrants();
        if (quadrants.isEmpty()) {
            return ResultGenerationPhase.NARRATIVE_GENERATING;
        }
        if (quadrants.hasFailed()) {
            return ResultGenerationPhase.RETRYING;
        }
        return ResultGenerationPhase.IMAGE_GENERATING;
    }

    private SurveyRecord saveNewSurveyWithRetry(String userNickname, OffsetDateTime now) {
        OffsetDateTime resultAvailableAt = now.plus(surveyPolicy.resultOpenDelay());
        CharacterPackSnapshot snapshot = characterPackRepository.findActiveSnapshot()
                .orElseThrow(() -> new LookyException(ErrorCode.INTERNAL_SERVER_ERROR));
        for (int attempt = 0; attempt < MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            try {
                return surveyRepository.saveNewSurvey(
                        userNickname,
                        generateCode(),
                        REQUIRED_PEER_SUBMISSION_COUNT,
                        now,
                        resultAvailableAt,
                        snapshot.packKey(),
                        snapshot.packVersion()
                );
            } catch (RuntimeException exception) {
                if (!isDuplicateCodeException(exception, "survey_code", "uk_surveys_survey_code")) {
                    throw exception;
                }
            }
        }
        throw new LookyException(ErrorCode.INTERNAL_SERVER_ERROR);
    }

    private SubmissionStartedResult savePeerSubmissionWithRetry(SurveyRecord survey, List<QuestionRecord> questions) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        for (int attempt = 0; attempt < MAX_CODE_GENERATION_ATTEMPTS; attempt++) {
            try {
                return submissionRepository.saveStartedSubmission(
                        survey.id(),
                        survey.userNickname(),
                        SubmitterType.PEER,
                        generateCode(),
                        questions,
                        now
                );
            } catch (RuntimeException exception) {
                if (!isDuplicateCodeException(exception, "submitter_key", "uk_submissions_submitter_key")) {
                    throw exception;
                }
            }
        }
        throw new LookyException(ErrorCode.INTERNAL_SERVER_ERROR);
    }

    private boolean isDuplicateCodeException(RuntimeException exception, String... keywords) {
        Throwable cause = exception;
        while (cause != null) {
            if (containsKeyword(cause.getMessage(), keywords)) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private boolean containsKeyword(String message, String... keywords) {
        if (message == null) {
            return false;
        }
        String normalized = message.toLowerCase(Locale.ROOT);
        for (String keyword : keywords) {
            if (normalized.contains(keyword.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    protected String generateCode() {
        StringBuilder builder = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            builder.append(CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)]);
        }
        return builder.toString();
    }
}
