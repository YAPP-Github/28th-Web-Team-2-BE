package com.looky.survey.application;

import com.looky.characterpack.application.CharacterPackRepository;
import com.looky.characterpack.application.CharacterPackSnapshot;
import com.looky.common.exception.ErrorCode;
import com.looky.common.exception.LookyException;
import com.looky.question.application.QuestionRecord;
import com.looky.question.domain.TraitCode;
import com.looky.result.application.ResultRecord;
import com.looky.result.application.ResultRepository;
import com.looky.result.application.ResultQuadrantRecord;
import com.looky.result.domain.QuadrantWorkStatus;
import com.looky.result.domain.ResultGenerationPhase;
import com.looky.result.domain.ResultQuadrantType;
import com.looky.submission.application.SubmissionQuestionRecord;
import com.looky.submission.application.SubmissionRecord;
import com.looky.submission.application.SubmissionRepository;
import com.looky.submission.domain.SubmissionStatus;
import com.looky.submission.domain.SubmitterType;
import com.looky.survey.application.dto.AnswerCommand;
import com.looky.survey.application.dto.CreateSurveyCommand;
import com.looky.survey.application.dto.SubmissionCompletedResult;
import com.looky.survey.application.dto.SubmissionStartedResult;
import com.looky.survey.application.dto.SubmitAnswersCommand;
import com.looky.survey.application.dto.SurveyCreatedResult;
import com.looky.survey.application.dto.SurveyStatusResult;
import com.looky.survey.domain.ResultStatus;
import com.looky.survey.domain.SurveyStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SurveyCommandServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-06-21T18:00:00Z"), ZoneId.of("Asia/Seoul"));
    private final FakeSurveyRepository surveyRepository = new FakeSurveyRepository();
    private final FakeQuestionRepository questionRepository = new FakeQuestionRepository();
    private final FakeSubmissionRepository submissionRepository = new FakeSubmissionRepository();
    private final FakeCharacterPackRepository characterPackRepository = new FakeCharacterPackRepository();
    private final FakeResultRepository resultRepository = new FakeResultRepository();
    private final SurveyCommandService service = new SurveyCommandService(
            surveyRepository,
            questionRepository,
            submissionRepository,
            characterPackRepository,
            clock,
            new SurveyPolicy(Duration.ofHours(24)),
            new ResultStatusResolver(submissionRepository, clock),
            resultRepository
    );

    @Test
    void createSurveyCreatesSurveyCodeAndResultAvailableAt() {
        SurveyCreatedResult result = service.createSurvey(new CreateSurveyCommand("만두"));

        assertEquals("만두", result.userNickname());
        assertNotNull(result.surveyCode());
        assertEquals(6, result.surveyCode().length());
        assertTrue(result.surveyCode().matches("[A-Za-z0-9]{6}"));
        assertEquals(SurveyStatus.DRAFT, result.surveyStatus());
        assertEquals(ResultStatus.WAITING_SELF_RESPONSE, result.resultStatus());
        assertEquals(3, result.requiredPeerSubmissionCount());
        assertEquals(OffsetDateTime.now(clock).plusHours(24), result.resultAvailableAt());
    }

    @Test
    void createSurveySnapshotsActiveCharacterPack() {
        service.createSurvey(new CreateSurveyCommand("만두"));

        SurveyRecord savedSurvey = surveyRepository.lastSavedSurvey();

        assertEquals("pomang", savedSurvey.characterPackKey());
        assertEquals("v1", savedSurvey.characterPackVersion());
    }

    @Test
    void createSurveyUsesConfiguredResultOpenDelay() {
        SurveyCommandService zeroDelayService = new SurveyCommandService(
                surveyRepository,
                questionRepository,
                submissionRepository,
                characterPackRepository,
                clock,
                new SurveyPolicy(Duration.ZERO),
                new ResultStatusResolver(submissionRepository, clock),
                resultRepository
        );

        SurveyCreatedResult result = zeroDelayService.createSurvey(new CreateSurveyCommand("만두"));

        assertEquals(OffsetDateTime.now(clock), result.resultAvailableAt());
    }

    @Test
    void createSurveyRetriesWhenSurveyCodeCollides() {
        surveyRepository.duplicateSurveyCodes.add("dup123");
        SurveyCommandService retryingService = new StubCodeSurveyCommandService(
                surveyRepository,
                questionRepository,
                submissionRepository,
                characterPackRepository,
                clock,
                new SurveyPolicy(Duration.ofHours(24)),
                new ResultStatusResolver(submissionRepository, clock),
                resultRepository,
                List.of("dup123", "new456")
        );

        SurveyCreatedResult result = retryingService.createSurvey(new CreateSurveyCommand("만두"));

        assertEquals("new456", result.surveyCode());
    }

    @Test
    void startSubmissionStartsSelfWhenNoSelfSubmissionExists() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals(SubmitterType.SELF, result.submitterType());
        assertEquals(SubmissionStatus.IN_PROGRESS, result.submissionStatus());
        assertEquals("만두", result.targetNickname());
    }

    @Test
    void startSubmissionAssignsTwoQuestionsForEachTrait() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        for (TraitCode traitCode : TraitCode.values()) {
            assertEquals(2, result.questions().stream().filter(question -> question.content().startsWith(traitCode.name())).count());
        }
    }

    @Test
    void startSubmissionReplacesSelfReferenceWithTargetNickname() {
        questionRepository.questionContentOverrides.put(1L, "매일 똑같은 반복 작업이 떨어지면 나는?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("손호민"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("매일 똑같은 반복 작업이 떨어지면 손호민은?", result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRendersSubjectTemplateWithNicknameParticles() {
        questionRepository.questionContentOverrides.put(1L, "나의 책·영화 취향은?");
        questionRepository.questionTemplateOverrides.put(1L, "{나:의} 책·영화 취향은?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("손호민"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("손호민의 책·영화 취향은?", result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRendersSubjectTemplateWithoutFinalConsonant() {
        questionRepository.questionContentOverrides.put(1L, "나는 남들이 하는 대로 따라하는 편인가?");
        questionRepository.questionTemplateOverrides.put(1L, "{나}는 남들이 하는 대로 따라하는 편인가?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("지우"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("지우는 남들이 하는 대로 따라하는 편인가?", result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRendersTopicTemplateWithShortFinalConsonantNickname() {
        questionRepository.questionContentOverrides.put(1L, "나는 남들이 하는 대로 따라하는 편인가?");
        questionRepository.questionTemplateOverrides.put(1L, "{나}는 남들이 하는 대로 따라하는 편인가?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("민준"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("민준이는 남들이 하는 대로 따라하는 편인가?", result.questions().getFirst().content());
    }

    @ParameterizedTest
    @CsvSource({
            "민준, 민준이는 오늘 민준이가 고른다.",
            "지우, 지우는 오늘 지우가 고른다.",
            "손호민, 손호민은 오늘 손호민이 고른다.",
            "김민수, 김민수는 오늘 김민수가 고른다.",
            "박서윤, 박서윤은 오늘 박서윤이 고른다.",
            "최하늘, 최하늘은 오늘 최하늘이 고른다.",
            "루키, 루키는 오늘 루키가 고른다.",
            "만두, 만두는 오늘 만두가 고른다.",
            "콩, 콩이는 오늘 콩이가 고른다.",
            "별, 별이는 오늘 별이가 고른다.",
            "햇살, 햇살이는 오늘 햇살이가 고른다.",
            "토리, 토리는 오늘 토리가 고른다.",
            "하린, 하린이는 오늘 하린이가 고른다.",
            "서아, 서아는 오늘 서아가 고른다.",
            "호민123, 호민123은 오늘 호민123이 고른다.",
            "루키7, 루키7은 오늘 루키7이 고른다.",
            "혜린, 혜린이는 오늘 혜린이가 고른다.",
            "유진, 유진이는 오늘 유진이가 고른다.",
            "수빈, 수빈이는 오늘 수빈이가 고른다.",
            "김수빈, 김수빈은 오늘 김수빈이 고른다."
    })
    void startSubmissionRendersVariousNicknames(String nickname, String expectedContent) {
        questionRepository.questionContentOverrides.put(1L, "나는 오늘 내가 고른다.");
        questionRepository.questionTemplateOverrides.put(1L, "{나}는 오늘 {나}가 고른다.");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand(nickname));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals(expectedContent, result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRendersSubjectTemplateWithFinalConsonantNickname() {
        questionRepository.questionContentOverrides.put(1L, "내가 새 학기 동아리를 고르는 상황이라면?");
        questionRepository.questionTemplateOverrides.put(1L, "{나:이가} 새 학기 동아리를 고르는 상황이라면?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("민준"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("민준이가 새 학기 동아리를 고르는 상황이라면?", result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRendersConditionalSubjectTemplate() {
        questionRepository.questionContentOverrides.put(1L, "잡아둔 약속이 당일날 엎어졌다. 나라면?");
        questionRepository.questionTemplateOverrides.put(1L, "잡아둔 약속이 당일날 엎어졌다. {나:이라면}?");
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("민준"));

        SubmissionStartedResult result = service.startSubmission(created.surveyCode());

        assertEquals("잡아둔 약속이 당일날 엎어졌다. 민준이라면?", result.questions().getFirst().content());
    }

    @Test
    void startSubmissionRetriesWhenPeerSubmitterKeyCollides() {
        submissionRepository.duplicateSubmitterKeys.add("dup111");
        SurveyCommandService retryingService = new StubCodeSurveyCommandService(
                surveyRepository,
                questionRepository,
                submissionRepository,
                characterPackRepository,
                clock,
                new SurveyPolicy(Duration.ofHours(24)),
                new ResultStatusResolver(submissionRepository, clock),
                resultRepository,
                List.of("survey1", "dup111", "peer22")
        );
        SurveyCreatedResult created = retryingService.createSurvey(new CreateSurveyCommand("만두"));
        SubmissionStartedResult selfSubmission = retryingService.startSubmission(created.surveyCode());
        retryingService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));

        SubmissionStartedResult peerSubmission = retryingService.startSubmission(created.surveyCode());

        assertEquals(SubmitterType.PEER, peerSubmission.submitterType());
        assertTrue(submissionRepository.savedSubmitterKeys.contains("peer22"));
    }

    @Test
    void startSubmissionFailsWhenAnyTraitHasFewerThanTwoActiveQuestions() {
        questionRepository.questionCountByTrait.put(TraitCode.AGREEABLENESS, 1);
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));

        LookyException exception = assertThrows(
                LookyException.class,
                () -> service.startSubmission(created.surveyCode())
        );

        assertEquals(ErrorCode.NOT_ENOUGH_ACTIVE_QUESTIONS, exception.errorCode());
    }

    @Test
    void startSubmissionFailsWhenSelfSubmissionAlreadyStartedButSurveyIsNotCollecting() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        service.startSubmission(created.surveyCode());

        LookyException exception = assertThrows(
                LookyException.class,
                () -> service.startSubmission(created.surveyCode())
        );

        assertEquals(ErrorCode.SURVEY_NOT_COLLECTING, exception.errorCode());
    }

    @Test
    void submitAnswersFailsWhenAnswerCountDoesNotMatchAssignedQuestions() {
        SubmissionRecord submission = submissionRepository.addInProgressSubmission(
                SubmitterType.PEER,
                List.of(
                        new SubmissionQuestionRecord(1L, 10L, Set.of(101L, 102L)),
                        new SubmissionQuestionRecord(2L, 20L, Set.of(201L, 202L))
                )
        );

        LookyException exception = assertThrows(
                LookyException.class,
                () -> service.submitAnswers(
                        submission.id(),
                        new SubmitAnswersCommand(List.of(new AnswerCommand(10L, 101L)))
                )
        );

        assertEquals(ErrorCode.INVALID_ANSWER_COUNT, exception.errorCode());
    }

    @Test
    void getSurveyStatusReturnsWaitingSelfResponseBeforeSelfCompletion() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.WAITING_SELF_RESPONSE, result.resultStatus());
        assertEquals(null, result.generationPhase());
        assertEquals(false, result.selfSubmitted());
        assertEquals(0, result.peerSubmissionCount());
    }

    @Test
    void getSurveyStatusReturnsCollectingPeerResponsesWhenSelfDoneAndPeerCountIsLow() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        submissionRepository.selfCompleted = true;
        submissionRepository.peerCompletedCount = 2;
        surveyRepository.markCollecting(created.surveyId());

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.COLLECTING_PEER_RESPONSES, result.resultStatus());
        assertEquals(null, result.generationPhase());
        assertEquals(true, result.selfSubmitted());
        assertEquals(2, result.peerSubmissionCount());
    }

    @Test
    void getSurveyStatusReturnsGeneratingWhenOpenTimeReachedWithLowPeerCount() {
        SurveyCommandService zeroDelayService = new SurveyCommandService(
                surveyRepository,
                questionRepository,
                submissionRepository,
                characterPackRepository,
                clock,
                new SurveyPolicy(Duration.ZERO),
                new ResultStatusResolver(submissionRepository, clock),
                resultRepository
        );
        SurveyCreatedResult created = zeroDelayService.createSurvey(new CreateSurveyCommand("만두"));
        submissionRepository.selfCompleted = true;
        submissionRepository.peerCompletedCount = 2;
        surveyRepository.markCollecting(created.surveyId());

        SurveyStatusResult result = zeroDelayService.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.GENERATING, result.resultStatus());
        assertEquals(ResultGenerationPhase.QUEUED, result.generationPhase());
        assertEquals(2, result.peerSubmissionCount());
        assertEquals(0, result.remainingSecondsToResultOpen());
    }

    @Test
    void submitAnswersAdvancesStoredResultStatusAfterSelfCompletion() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        SubmissionStartedResult selfSubmission = service.startSubmission(created.surveyCode());

        service.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));

        SurveyRecord storedSurvey = surveyRepository.findById(created.surveyId()).orElseThrow();
        assertEquals(SurveyStatus.COLLECTING, storedSurvey.surveyStatus());
        assertEquals(ResultStatus.COLLECTING_PEER_RESPONSES, storedSurvey.resultStatus());
    }

    @Test
    void startSubmissionAllowsMorePeersThanRequiredCountWhileResultIsGenerating() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        SubmissionStartedResult selfSubmission = service.startSubmission(created.surveyCode());
        service.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));

        for (int i = 0; i < 4; i++) {
            SubmissionStartedResult peerSubmission = service.startSubmission(created.surveyCode());
            assertEquals(SubmitterType.PEER, peerSubmission.submitterType());
            service.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(4, result.peerSubmissionCount());
        assertEquals(ResultStatus.GENERATING, result.resultStatus());
        assertEquals(ResultGenerationPhase.QUEUED, result.generationPhase());
    }

    @Test
    void getSurveyStatusReturnsGeneratingWhenPeerCountIsEnoughBeforeOpenTime() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        submissionRepository.selfCompleted = true;
        submissionRepository.peerCompletedCount = 3;
        surveyRepository.markCollecting(created.surveyId());

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.GENERATING, result.resultStatus());
        assertEquals(ResultGenerationPhase.QUEUED, result.generationPhase());
        assertEquals(3, result.peerSubmissionCount());
        assertTrue(result.remainingSecondsToResultOpen() > 0);
    }

    @Test
    void getSurveyStatusReturnsStoredGenerationPhaseWhenPresent() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        surveyRepository.markCollecting(created.surveyId());
        surveyRepository.updateResultStatus(created.surveyId(), ResultStatus.GENERATING);
        surveyRepository.updateGenerationPhase(created.surveyId(), ResultGenerationPhase.IMAGE_GENERATING);

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.GENERATING, result.resultStatus());
        assertEquals(ResultGenerationPhase.IMAGE_GENERATING, result.generationPhase());
    }

    @Test
    void getSurveyStatusInfersGenerationPhaseFromResultWhenStoredPhaseIsMissing() {
        SurveyCreatedResult created = service.createSurvey(new CreateSurveyCommand("만두"));
        surveyRepository.markCollecting(created.surveyId());
        surveyRepository.updateResultStatus(created.surveyId(), ResultStatus.GENERATING);
        resultRepository.save(new ResultRecord(1L, created.surveyId(), List.of(
                new ResultQuadrantRecord(ResultQuadrantType.OPEN, null, null, null, null, null, QuadrantWorkStatus.FAILED, 1)
        )));

        SurveyStatusResult result = service.getSurveyStatus(created.surveyCode());

        assertEquals(ResultStatus.GENERATING, result.resultStatus());
        assertEquals(ResultGenerationPhase.RETRYING, result.generationPhase());
    }

    private SubmitAnswersCommand answersFrom(SubmissionStartedResult submission) {
        return new SubmitAnswersCommand(
                submission.questions().stream()
                        .map(question -> new AnswerCommand(
                                question.questionId(),
                                question.options().getFirst().answerOptionId()
                        ))
                        .toList()
        );
    }

    private static final class StubCodeSurveyCommandService extends SurveyCommandService {
        private final Queue<String> codes;

        private StubCodeSurveyCommandService(
                SurveyRepository surveyRepository,
                com.looky.question.application.QuestionRepository questionRepository,
                SubmissionRepository submissionRepository,
                CharacterPackRepository characterPackRepository,
                Clock clock,
                SurveyPolicy surveyPolicy,
                ResultStatusResolver resultStatusResolver,
                ResultRepository resultRepository,
                List<String> codes
        ) {
            super(surveyRepository, questionRepository, submissionRepository, characterPackRepository, clock, surveyPolicy, resultStatusResolver, resultRepository);
            this.codes = new ArrayDeque<>(codes);
        }

        @Override
        protected String generateCode() {
            return codes.remove();
        }
    }

    private static final class FakeSurveyRepository implements SurveyRepository {
        private long sequence = 1;
        private final Map<Long, SurveyRecord> surveys = new LinkedHashMap<>();
        private final Set<String> duplicateSurveyCodes = new HashSet<>();
        
        SurveyRecord lastSavedSurvey() {
            return surveys.get(sequence - 1);
        }

        @Override
        public SurveyRecord saveNewSurvey(
                String userNickname,
                String surveyCode,
                int requiredPeerSubmissionCount,
                OffsetDateTime now,
                OffsetDateTime resultAvailableAt,
                String characterPackKey,
                String characterPackVersion
        ) {
            if (duplicateSurveyCodes.remove(surveyCode)) {
                throw new RuntimeException("duplicate uk_surveys_survey_code: " + surveyCode);
            }
            SurveyRecord survey = new SurveyRecord(
                    sequence++,
                    userNickname,
                    surveyCode,
                    SurveyStatus.DRAFT,
                    ResultStatus.WAITING_SELF_RESPONSE,
                    0,
                    requiredPeerSubmissionCount,
                    resultAvailableAt,
                    now,
                    characterPackKey,
                    characterPackVersion
            );
            surveys.put(survey.id(), survey);
            return survey;
        }

        @Override
        public Optional<SurveyRecord> findById(Long surveyId) {
            return Optional.ofNullable(surveys.get(surveyId));
        }

        @Override
        public Optional<SurveyRecord> findBySurveyCode(String surveyCode) {
            return surveys.values().stream()
                    .filter(survey -> survey.surveyCode().equals(surveyCode))
                    .findFirst();
        }

        @Override
        public List<SurveyRecord> findResultGenerationCandidates(OffsetDateTime now) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void markCollecting(Long surveyId) {
            SurveyRecord survey = surveys.get(surveyId);
            surveys.put(surveyId, new SurveyRecord(
                    survey.id(),
                    survey.userNickname(),
                    survey.surveyCode(),
                    SurveyStatus.COLLECTING,
                    survey.resultStatus(),
                    survey.resultGenerationAttemptCount(),
                    survey.requiredPeerSubmissionCount(),
                    survey.resultAvailableAt(),
                    survey.createdAt(),
                    survey.generationPhase(),
                    survey.characterPackKey(),
                    survey.characterPackVersion()
            ));
        }

        @Override
        public boolean markGenerating(Long surveyId, int maxAttempts) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void updateResultStatus(Long surveyId, ResultStatus resultStatus) {
            SurveyRecord survey = surveys.get(surveyId);
            surveys.put(surveyId, new SurveyRecord(
                    survey.id(),
                    survey.userNickname(),
                    survey.surveyCode(),
                    survey.surveyStatus(),
                    resultStatus,
                    survey.resultGenerationAttemptCount(),
                    survey.requiredPeerSubmissionCount(),
                    survey.resultAvailableAt(),
                    survey.createdAt(),
                    resultStatus == ResultStatus.GENERATING ? survey.generationPhase() : null,
                    survey.characterPackKey(),
                    survey.characterPackVersion()
            ));
        }

        @Override
        public void syncResultStatus(Long surveyId, ResultStatus resultStatus) {
            SurveyRecord survey = surveys.get(surveyId);
            if (List.of(
                    ResultStatus.WAITING_SELF_RESPONSE,
                    ResultStatus.COLLECTING_PEER_RESPONSES,
                    ResultStatus.WAITING_RESULT_OPEN_TIME,
                    ResultStatus.GENERATING
            ).contains(survey.resultStatus())) {
                updateResultStatus(surveyId, resultStatus);
            }
        }

        @Override
        public void updateGenerationPhase(Long surveyId, ResultGenerationPhase generationPhase) {
            SurveyRecord survey = surveys.get(surveyId);
            surveys.put(surveyId, new SurveyRecord(
                    survey.id(),
                    survey.userNickname(),
                    survey.surveyCode(),
                    survey.surveyStatus(),
                    survey.resultStatus(),
                    survey.resultGenerationAttemptCount(),
                    survey.requiredPeerSubmissionCount(),
                    survey.resultAvailableAt(),
                    survey.createdAt(),
                    generationPhase,
                    survey.characterPackKey(),
                    survey.characterPackVersion()
            ));
        }
    }

    private static final class FakeCharacterPackRepository implements CharacterPackRepository {
        private CharacterPackSnapshot activeSnapshot = new CharacterPackSnapshot("pomang", "v1");

        @Override
        public Optional<CharacterPackSnapshot> findActiveSnapshot() {
            return Optional.of(activeSnapshot);
        }

        @Override
        public Optional<com.looky.characterpack.application.CharacterPackVariantRecord> findPrimaryVariant(
                String packKey,
                String packVersion,
                com.looky.result.domain.ResultQuadrantType quadrantType
        ) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public java.util.List<com.looky.characterpack.application.CharacterPackVariantRecord> findReferenceVariants(
                String packKey,
                String packVersion
        ) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }
    }

    private static final class FakeResultRepository implements ResultRepository {
        private final Map<Long, ResultRecord> results = new LinkedHashMap<>();

        void save(ResultRecord result) {
            results.put(result.surveyId(), result);
        }

        @Override
        public Optional<ResultRecord> findBySurveyId(Long surveyId) {
            return Optional.ofNullable(results.get(surveyId));
        }

        @Override
        public boolean existsBySurveyId(Long surveyId) {
            return results.containsKey(surveyId);
        }

        @Override
        public boolean hasNarrative(Long surveyId) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void markQuadrantImageReady(Long surveyId, ResultQuadrantType quadrantType, String s3ObjectKey, String selectedVariantKey) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void markQuadrantImageFailed(Long surveyId, ResultQuadrantType quadrantType, String failureReason) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void saveNarrative(Long surveyId, List<com.looky.result.application.ResultAnswerAdjectiveRecord> answers, com.looky.result.application.ResultNarrative narrative, OffsetDateTime now) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }

        @Override
        public void saveReadyResult(Long surveyId, List<ResultQuadrantRecord> quadrants, OffsetDateTime now) {
            throw new UnsupportedOperationException("not used in survey command tests");
        }
    }

    private static final class FakeQuestionRepository implements com.looky.question.application.QuestionRepository {
        private final Map<TraitCode, Integer> questionCountByTrait = new EnumMap<>(TraitCode.class);
        private final Map<Long, String> questionContentOverrides = new LinkedHashMap<>();
        private final Map<Long, String> questionTemplateOverrides = new LinkedHashMap<>();

        @Override
        public List<QuestionRecord> findRandomActiveQuestionsByTrait(int countPerTrait, SubmitterType submitterType) {
            List<QuestionRecord> questions = new ArrayList<>();
            long questionId = 1;
            for (TraitCode traitCode : TraitCode.values()) {
                int questionCount = questionCountByTrait.getOrDefault(traitCode, countPerTrait);
                for (int i = 0; i < questionCount; i++) {
                    questions.add(new QuestionRecord(
                        questionId,
                        traitCode,
                        questionContentOverrides.getOrDefault(questionId, traitCode.name() + " 질문 " + questionId),
                        questionTemplateOverrides.get(questionId),
                        List.of(
                                new QuestionRecord.AnswerOptionRecord(questionId * 10 + 1, 1, "답변 1"),
                                new QuestionRecord.AnswerOptionRecord(questionId * 10 + 2, 2, "답변 2"),
                                new QuestionRecord.AnswerOptionRecord(questionId * 10 + 3, 3, "답변 3"),
                                new QuestionRecord.AnswerOptionRecord(questionId * 10 + 4, 4, "답변 4"),
                                new QuestionRecord.AnswerOptionRecord(questionId * 10 + 5, 5, "답변 5")
                        )
                    ));
                    questionId++;
                }
            }
            return questions;
        }
    }

    private static final class FakeSubmissionRepository implements SubmissionRepository {
        private long sequence = 1;
        private boolean selfCompleted;
        private long peerCompletedCount;
        private final Map<Long, SubmissionRecord> submissions = new LinkedHashMap<>();
        private final Set<String> duplicateSubmitterKeys = new HashSet<>();
        private final List<String> savedSubmitterKeys = new ArrayList<>();

        @Override
        public boolean existsSelfSubmission(Long surveyId) {
            return submissions.values().stream()
                    .anyMatch(submission -> submission.surveyId().equals(surveyId)
                            && submission.submitterType() == SubmitterType.SELF);
        }

        @Override
        public boolean existsCompletedSelfSubmission(Long surveyId) {
            return selfCompleted || submissions.values().stream()
                    .anyMatch(submission -> submission.surveyId().equals(surveyId)
                            && submission.submitterType() == SubmitterType.SELF
                            && submission.submissionStatus() == SubmissionStatus.COMPLETED);
        }

        @Override
        public long countCompletedPeerSubmissions(Long surveyId) {
            return peerCompletedCount;
        }

        @Override
        public SubmissionStartedResult saveStartedSubmission(Long surveyId, String targetNickname, SubmitterType submitterType, String submitterKey, List<QuestionRecord> questions, OffsetDateTime now) {
            if (duplicateSubmitterKeys.remove(submitterKey)) {
                throw new RuntimeException("duplicate uk_submissions_submitter_key: " + submitterKey);
            }
            savedSubmitterKeys.add(submitterKey);
            long submissionId = sequence++;
            List<SubmissionQuestionRecord> assigned = questions.stream()
                    .map(question -> new SubmissionQuestionRecord(
                            question.questionId(),
                            question.questionId(),
                            question.options().stream().map(QuestionRecord.AnswerOptionRecord::answerOptionId).collect(java.util.stream.Collectors.toSet())
                    ))
                    .toList();
            submissions.put(submissionId, new SubmissionRecord(submissionId, surveyId, submitterType, SubmissionStatus.IN_PROGRESS, assigned));

            return new SubmissionStartedResult(
                    submissionId,
                    submitterType,
                    SubmissionStatus.IN_PROGRESS,
                    targetNickname,
                    questions.stream()
                            .map(question -> new com.looky.survey.application.dto.QuestionResult(
                                    question.questionId(),
                                    Math.toIntExact(question.questionId()),
                                    question.content(),
                                    question.options().stream()
                                            .map(option -> new com.looky.survey.application.dto.QuestionResult.AnswerOptionResult(option.answerOptionId(), option.sequence(), option.content()))
                                            .toList()
                            ))
                            .toList()
            );
        }

        @Override
        public Optional<SubmissionRecord> findInProgressSubmission(Long submissionId) {
            return Optional.ofNullable(submissions.get(submissionId));
        }

        @Override
        public SubmissionCompletedResult completeSubmission(Long submissionId, List<AnswerCommand> answers, OffsetDateTime now) {
            SubmissionRecord submission = submissions.get(submissionId);
            submissions.put(submissionId, new SubmissionRecord(
                    submission.id(),
                    submission.surveyId(),
                    submission.submitterType(),
                    SubmissionStatus.COMPLETED,
                    submission.questions()
            ));
            if (submission.submitterType() == SubmitterType.SELF) {
                selfCompleted = true;
            } else {
                peerCompletedCount++;
            }
            return new SubmissionCompletedResult(submissionId, submission.submitterType(), SubmissionStatus.COMPLETED, now);
        }

        SubmissionRecord addInProgressSubmission(SubmitterType submitterType, List<SubmissionQuestionRecord> questions) {
            long id = sequence++;
            SubmissionRecord submission = new SubmissionRecord(id, 1L, submitterType, SubmissionStatus.IN_PROGRESS, questions);
            submissions.put(id, submission);
            return submission;
        }
    }
}
