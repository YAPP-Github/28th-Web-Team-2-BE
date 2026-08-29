set @trait_code_snapshot_column_exists = (
    select count(*)
    from information_schema.columns
    where table_schema = database()
      and table_name = 'submission_questions'
      and column_name = 'trait_code_snapshot'
);
set @add_trait_code_snapshot_column = if(
    @trait_code_snapshot_column_exists = 0,
    'alter table submission_questions add column trait_code_snapshot varchar(40) null after question_content_snapshot',
    'select 1'
);
prepare add_trait_code_snapshot_column_stmt from @add_trait_code_snapshot_column;
execute add_trait_code_snapshot_column_stmt;
deallocate prepare add_trait_code_snapshot_column_stmt;

update submission_questions submission_question
set submission_question.trait_code_snapshot = (
    select question.trait_code
    from questions question
    where question.id = submission_question.question_id
)
where submission_question.trait_code_snapshot is null;

set @trait_code_snapshot_nullable = (
    select case when is_nullable = 'YES' then 1 else 0 end
    from information_schema.columns
    where table_schema = database()
      and table_name = 'submission_questions'
      and column_name = 'trait_code_snapshot'
);
set @make_trait_code_snapshot_not_null = if(
    @trait_code_snapshot_nullable = 1,
    'alter table submission_questions modify column trait_code_snapshot varchar(40) not null',
    'select 1'
);
prepare make_trait_code_snapshot_not_null_stmt from @make_trait_code_snapshot_not_null;
execute make_trait_code_snapshot_not_null_stmt;
deallocate prepare make_trait_code_snapshot_not_null_stmt;
