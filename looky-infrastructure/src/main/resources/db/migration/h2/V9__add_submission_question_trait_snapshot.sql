alter table submission_questions add column if not exists trait_code_snapshot varchar(40);

update submission_questions submission_question
set trait_code_snapshot = (
    select question.trait_code
    from questions question
    where question.id = submission_question.question_id
)
where submission_question.trait_code_snapshot is null;

alter table submission_questions alter column trait_code_snapshot varchar(40) not null;
