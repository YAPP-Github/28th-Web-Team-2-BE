package com.looky.question.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AnswerOptionJpaRepository extends JpaRepository<AnswerOptionJpaEntity, Long> {
    List<AnswerOptionJpaEntity> findByQuestion_IdInAndActiveTrueOrderByQuestion_IdAscSequenceAsc(Collection<Long> questionIds);

    List<AnswerOptionJpaEntity> findByQuestion_IdInOrderByQuestion_IdAscSequenceAsc(Collection<Long> questionIds);
}
