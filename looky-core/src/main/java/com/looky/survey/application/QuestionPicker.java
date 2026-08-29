package com.looky.survey.application;

import com.looky.common.exception.ErrorCode;
import com.looky.common.exception.LookyException;
import com.looky.question.application.QuestionRecord;
import com.looky.question.application.QuestionRepository;
import com.looky.question.domain.TraitCode;
import com.looky.submission.domain.SubmitterType;

import java.util.List;

final class QuestionPicker {

    private static final int QUESTION_COUNT_PER_TRAIT = 2;

    private final QuestionRepository questionRepository;

    QuestionPicker(QuestionRepository questionRepository) {
        this.questionRepository = questionRepository;
    }

    List<QuestionRecord> pick(SubmitterType submitterType) {
        List<QuestionRecord> questions = questionRepository.findRandomActiveQuestionsByTrait(
                QUESTION_COUNT_PER_TRAIT,
                submitterType
        );
        if (!hasRequiredQuestions(questions)) {
            throw new LookyException(ErrorCode.NOT_ENOUGH_ACTIVE_QUESTIONS);
        }
        return questions;
    }

    private static boolean hasRequiredQuestions(List<QuestionRecord> questions) {
        if (questions.size() != TraitCode.values().length * QUESTION_COUNT_PER_TRAIT) {
            return false;
        }
        for (TraitCode traitCode : TraitCode.values()) {
            if (countQuestionsForTrait(questions, traitCode) != QUESTION_COUNT_PER_TRAIT) {
                return false;
            }
        }
        return true;
    }

    private static long countQuestionsForTrait(
            List<QuestionRecord> questions,
            TraitCode traitCode
    ) {
        long count = 0;
        for (QuestionRecord question : questions) {
            if (question.traitCode() == traitCode) {
                count++;
            }
        }
        return count;
    }
}
