package com.looky.api.survey;

import com.looky.api.LookyApiApplication;
import com.looky.question.application.QuestionRecord;
import com.looky.question.application.QuestionRepository;
import com.looky.question.domain.TraitCode;
import com.looky.result.application.ResultGenerationService;
import com.looky.result.application.ResultGenerationSourceReader;
import com.looky.result.application.ResultQueryService;
import com.looky.survey.application.SurveyService;
import com.looky.survey.application.dto.AnswerCommand;
import com.looky.survey.application.dto.CreateSurveyCommand;
import com.looky.survey.application.dto.QuestionResult;
import com.looky.survey.application.dto.SubmissionCompletedResult;
import com.looky.survey.application.dto.SubmissionStartedResult;
import com.looky.survey.application.dto.SubmitAnswersCommand;
import com.looky.survey.application.dto.SurveyCreatedResult;
import com.looky.survey.application.dto.SurveyResultResult;
import com.looky.survey.domain.ResultStatus;
import com.looky.submission.domain.SubmissionStatus;
import com.looky.submission.domain.SubmitterType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(
        classes = LookyApiApplication.class,
        properties = {
                "looky.survey.result-open-delay=0m",
                "looky.result-generation.fixed-delay=3600000"
        }
)
@ActiveProfiles("test")
class SurveyResultFlowIntegrationTest {

    @Autowired
    private SurveyService surveyService;

    @Autowired
    private ResultGenerationService resultGenerationService;

    @Autowired
    private ResultQueryService resultQueryService;

    @Autowired
    private ResultGenerationSourceReader resultGenerationSourceReader;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private DataSource dataSource;

    @Test
    void questionSelectionAssignsTwoActiveQuestionsForEachTrait() {
        List<QuestionRecord> questions = questionRepository.findRandomActiveQuestionsByTrait(2, SubmitterType.SELF);

        assertEquals(8, questions.size());
        for (TraitCode traitCode : TraitCode.values()) {
            assertEquals(2, questions.stream().filter(question -> question.traitCode() == traitCode).count());
        }
    }

    @Test
    void questionBankContainsTwentyTemplatedActiveQuestionsPerTrait() throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     select
                         count(*) as total_questions,
                         sum(case when active = true then 1 else 0 end) as active_questions,
                         sum(case when active = true and content_self_template is not null and content_peer_template is not null then 1 else 0 end) as templated_active_questions
                     from questions
                     """);
             var resultSet = statement.executeQuery()) {
            resultSet.next();

            assertEquals(80, resultSet.getInt("total_questions"));
            assertEquals(80, resultSet.getInt("active_questions"));
            assertEquals(80, resultSet.getInt("templated_active_questions"));
        }

        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     select trait_code, count(*) as active_count
                     from questions
                     where active = true
                     group by trait_code
                     """);
             var resultSet = statement.executeQuery()) {
            int traitCount = 0;
            while (resultSet.next()) {
                assertEquals(20, resultSet.getInt("active_count"));
                traitCount++;
            }
            assertEquals(4, traitCount);
        }
    }

    @Test
    void surveyFlowGeneratesAndReadsFakeResult() {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));
        for (int i = 0; i < 3; i++) {
            SubmissionStartedResult peerSubmission = surveyService.startSubmission(survey.surveyCode());
            surveyService.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }

        int generatedCount = resultGenerationService.generateReadyResults();
        SurveyResultResult result = resultQueryService.getSurveyResult(survey.surveyCode());

        assertEquals(1, generatedCount);
        assertEquals(survey.surveyCode(), result.surveyCode());
        assertEquals(ResultStatus.READY, result.resultStatus());
        assertEquals("https://signed.test/surveys/" + survey.surveyCode() + "/results/OPEN.png", result.quadrantImageUrls().get("OPEN"));
        assertEquals("https://signed.test/surveys/" + survey.surveyCode() + "/results/BLIND.png", result.quadrantImageUrls().get("BLIND"));
        assertEquals("https://signed.test/surveys/" + survey.surveyCode() + "/results/HIDDEN.png", result.quadrantImageUrls().get("HIDDEN"));
        assertEquals("https://signed.test/surveys/" + survey.surveyCode() + "/results/UNKNOWN.png", result.quadrantImageUrls().get("UNKNOWN"));
        assertEquals("마음을 잘 여는", result.overall().keyword());
        assertEquals("대화를 여는 다정한 기운", result.overall().analysisTitle());
        assertEquals(3, result.overall().tip().lines().count());
        assertEquals("세상을 OPEN 하게 누비는", result.quadrants().get("OPEN").oneLineDefinition());
        assertEquals(2, result.quadrants().get("OPEN").adjectiveKeywords().size());
        assertEquals("OPEN", result.quadrants().keySet().toArray()[0]);
    }

    @Test
    void resultQueryReturnsCollectingWhenPeerSubmissionsAreBelowThreshold() {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));
        for (int i = 0; i < 2; i++) {
            SubmissionStartedResult peerSubmission = surveyService.startSubmission(survey.surveyCode());
            surveyService.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }

        SurveyResultResult result = resultQueryService.getSurveyResult(survey.surveyCode());

        assertEquals(ResultStatus.COLLECTING_PEER_RESPONSES, result.resultStatus());
        assertEquals(null, result.quadrantImageUrls());
    }

    @Test
    void surveyFlowAcceptsAdditionalPeerResponsesAfterRequiredCountIsReached() {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));
        for (int i = 0; i < 3; i++) {
            SubmissionStartedResult peerSubmission = surveyService.startSubmission(survey.surveyCode());
            surveyService.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }
        resultGenerationService.generateReadyResults();

        SubmissionStartedResult extraPeerSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(extraPeerSubmission.submissionId(), answersFrom(extraPeerSubmission));

        var status = surveyService.getSurveyStatus(survey.surveyCode());

        assertEquals(SubmitterType.PEER, extraPeerSubmission.submitterType());
        assertEquals(4, status.peerSubmissionCount());
        assertEquals(ResultStatus.READY, status.resultStatus());
    }

    @Test
    void resultGenerationSourceReaderKeepsSelfAndPeerAnswerSourcesSeparate() {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));
        for (int i = 0; i < 3; i++) {
            SubmissionStartedResult peerSubmission = surveyService.startSubmission(survey.surveyCode());
            surveyService.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }

        var answers = resultGenerationSourceReader.readCompletedAnswers(survey.surveyId());

        assertEquals(32, answers.size());
        assertEquals(32, answers.stream().map(answer -> answer.submissionAnswerId()).distinct().count());
        assertEquals(8, answers.stream().filter(answer -> answer.submitterType() == SubmitterType.SELF).count());
        assertEquals(24, answers.stream().filter(answer -> answer.submitterType() == SubmitterType.PEER).count());
        assertEquals(8, answers.stream().filter(answer -> answer.respondentLabel().equals("SELF")).count());
        assertEquals(8, answers.stream().filter(answer -> answer.respondentLabel().equals("PEER_1")).count());
        assertEquals(8, answers.stream().filter(answer -> answer.respondentLabel().equals("PEER_2")).count());
        assertEquals(8, answers.stream().filter(answer -> answer.respondentLabel().equals("PEER_3")).count());
        assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.OPENNESS).count());
        assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.CONSCIENTIOUSNESS).count());
        assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.EXTRAVERSION).count());
        assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.AGREEABLENESS).count());
        assertEquals(false, answers.stream().anyMatch(answer -> answer.questionSnapshot().isBlank()));
        assertEquals(false, answers.stream().anyMatch(answer -> answer.answerSnapshot().isBlank()));
        assertEquals(false, answers.stream().anyMatch(answer -> !answer.adjectives().isEmpty()));
    }

    @Test
    void resultGenerationSourceReaderKeepsSubmissionTimeTraitsAfterQuestionBankChanges() throws SQLException {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        surveyService.submitAnswers(selfSubmission.submissionId(), answersFrom(selfSubmission));
        for (int i = 0; i < 3; i++) {
            SubmissionStartedResult peerSubmission = surveyService.startSubmission(survey.surveyCode());
            surveyService.submitAnswers(peerSubmission.submissionId(), answersFrom(peerSubmission));
        }

        Long mutatedQuestionId = selfSubmission.questions().getFirst().questionId();
        TraitCode originalTrait = readQuestionTrait(mutatedQuestionId);
        TraitCode replacementTrait = replacementTraitFor(originalTrait);
        overwriteQuestionTrait(mutatedQuestionId, replacementTrait);

        try {
            var answers = resultGenerationSourceReader.readCompletedAnswers(survey.surveyId());

            assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.OPENNESS).count());
            assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.CONSCIENTIOUSNESS).count());
            assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.EXTRAVERSION).count());
            assertEquals(8, answers.stream().filter(answer -> answer.traitCode() == TraitCode.AGREEABLENESS).count());
        } finally {
            overwriteQuestionTrait(mutatedQuestionId, originalTrait);
        }
    }

    @Test
    void submitAnswersAcceptsAssignedOptionsAfterQuestionBankDeactivation() throws SQLException {
        SurveyCreatedResult survey = surveyService.createSurvey(new CreateSurveyCommand("만두"));

        SubmissionStartedResult selfSubmission = surveyService.startSubmission(survey.surveyCode());
        updateAssignedAnswerOptionsActive(selfSubmission, false);

        try {
            SubmissionCompletedResult completed = surveyService.submitAnswers(
                    selfSubmission.submissionId(),
                    answersFrom(selfSubmission)
            );

            assertEquals(SubmissionStatus.COMPLETED, completed.submissionStatus());
            assertEquals(SubmitterType.SELF, completed.submitterType());
        } finally {
            updateAssignedAnswerOptionsActive(selfSubmission, true);
        }
    }

    private SubmitAnswersCommand answersFrom(SubmissionStartedResult submission) {
        List<AnswerCommand> answers = submission.questions().stream()
                .map(this::firstAnswer)
                .toList();
        return new SubmitAnswersCommand(answers);
    }

    private AnswerCommand firstAnswer(QuestionResult question) {
        return new AnswerCommand(
                question.questionId(),
                question.options().getFirst().answerOptionId()
        );
    }

    private void overwriteQuestionTrait(Long questionId, TraitCode traitCode) throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     update questions
                     set trait_code = ?
                     where id = ?
                     """)) {
            statement.setString(1, traitCode.name());
            statement.setLong(2, questionId);
            assertEquals(1, statement.executeUpdate());
        }
    }

    private TraitCode readQuestionTrait(Long questionId) throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     select trait_code
                     from questions
                     where id = ?
                     """)) {
            statement.setLong(1, questionId);
            try (var resultSet = statement.executeQuery()) {
                resultSet.next();
                return TraitCode.valueOf(resultSet.getString("trait_code"));
            }
        }
    }

    private TraitCode replacementTraitFor(TraitCode originalTrait) {
        return java.util.Arrays.stream(TraitCode.values())
                .filter(candidate -> candidate != originalTrait)
                .findFirst()
                .orElseThrow();
    }

    private void updateAssignedAnswerOptionsActive(SubmissionStartedResult submission, boolean active) throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     update answer_options
                     set active = ?
                     where id = ?
                     """)) {
            for (QuestionResult question : submission.questions()) {
                for (QuestionResult.AnswerOptionResult option : question.options()) {
                    statement.setBoolean(1, active);
                    statement.setLong(2, option.answerOptionId());
                    assertEquals(1, statement.executeUpdate());
                }
            }
        }
    }
}
