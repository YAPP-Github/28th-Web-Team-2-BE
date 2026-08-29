-- 사분면 한줄 정의(oneLineDefinition) 신규 컬럼
alter table result_quadrants add column one_line_definition varchar(255) null;

-- 2단계 이미지 생성 변수 6개(ResultQuadrantImage)를 JSON으로 보관하는 컬럼.
-- 구 image_prompt(영어 단문) 컬럼을 대체한다. image_prompt 컬럼은 하위호환/롤백을 위해 남겨둔다.
alter table result_quadrants add column image_json text null;
