alter table evidence add column witness_statement boolean not null default false;
alter table jobs alter column evidence_id drop not null;
create table contradictions(id uuid primary key, case_id uuid not null references cases,
  segment_a uuid not null references segments on delete cascade, quote_a text not null,
  segment_b uuid not null references segments on delete cascade, quote_b text not null,
  reason text not null, confidence double precision not null, status text not null default 'PROPOSED',
  reviewed_by uuid references users, reviewed_at timestamptz,
  unique(segment_a, quote_a, segment_b, quote_b));
