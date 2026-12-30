create table users(id uuid primary key, email text unique not null, password_hash text not null, role text not null check (role in ('ADMIN','LAWYER','VIEWER')));
create table cases(id uuid primary key, owner_id uuid not null references users, title text not null, description text, status text not null, created_at timestamptz not null);
create table case_members(id uuid primary key, case_id uuid not null references cases, user_id uuid not null references users, unique(case_id,user_id));
create table evidence(id uuid primary key, case_id uuid not null references cases, filename text not null, type text not null, size bigint not null, sha256 char(64) not null, storage_key text not null, uploaded_by uuid not null references users, uploaded_at timestamptz not null);
create table audit_log(id bigserial primary key, case_id uuid, user_id uuid not null, action text not null, detail text, at timestamptz not null, prev_hash text not null, hash text not null);
create function audit_immutable() returns trigger language plpgsql as $$ begin raise exception 'audit_log is append-only'; end $$;
create trigger audit_no_change before update or delete on audit_log for each row execute function audit_immutable();
