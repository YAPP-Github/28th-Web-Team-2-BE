package com.looky.survey.application;

import com.looky.common.exception.ErrorCode;
import com.looky.common.exception.LookyException;
import com.looky.submission.application.SubmissionQuestionRecord;
import com.looky.submission.application.SubmissionRecord;
import com.looky.survey.application.dto.AnswerCommand;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

final class SubmissionAnswerValidator {

    private SubmissionAnswerValidator() {
    }

    static void validate(SubmissionRecord submission, List<AnswerCommand> answers) {
        if (answers == null || answers.size() != submission.questions().size()) {
            throw new LookyException(ErrorCode.INVALID_ANSWER_COUNT);
        }

        Map<Long, SubmissionQuestionRecord> assignedQuestions = new HashMap<>();
        for (SubmissionQuestionRecord question : submission.questions()) {
            assignedQuestions.put(question.questionId(), question);
        }

        HashSet<Long> seenQuestionIds = new HashSet<>();
        for (AnswerCommand answer : answers) {
            validateAnswer(answer, seenQuestionIds, assignedQuestions);
        }
    }

    private static void validateAnswer(
            AnswerCommand answer,
            HashSet<Long> seenQuestionIds,
            Map<Long, SubmissionQuestionRecord> assignedQuestions
    ) {
        if (answer.questionId() == null || answer.answerOptionId() == null) {
            throw new LookyException(ErrorCode.ANSWER_REQUIRED);
        }
        if (!seenQuestionIds.add(answer.questionId())) {
            throw new LookyException(ErrorCode.DUPLICATED_QUESTION);
        }

        SubmissionQuestionRecord assignedQuestion = assignedQuestions.get(answer.questionId());
        if (assignedQuestion == null) {
            throw new LookyException(ErrorCode.QUESTION_NOT_IN_SUBMISSION);
        }
        if (!assignedQuestion.answerOptionIds().contains(answer.answerOptionId())) {
            throw new LookyException(ErrorCode.INVALID_ANSWER_OPTION);
        }
    }
}
