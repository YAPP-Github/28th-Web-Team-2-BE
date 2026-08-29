alter table questions add column if not exists content_self_template text;
alter table questions add column if not exists content_peer_template text;

update questions
set content_self_template = content_self
where content_self_template is null;

update questions
set content_peer_template = content_peer
where content_peer_template is null;
