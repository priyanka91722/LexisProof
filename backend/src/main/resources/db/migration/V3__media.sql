alter table segments add column start_ms bigint, add column end_ms bigint, add column edited_text text;
create table image_checks(evidence_id uuid primary key references evidence, metadata_json text not null, ela_key text, phash bigint not null, indicators_json text not null);
