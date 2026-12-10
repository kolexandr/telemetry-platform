create table users (
    id            uuid        primary key default gen_random_uuid(),
    email         text        not null,
    password_hash text        not null,
    created_at    timestamptz not null default now(),
    constraint users_email_key unique (email),
    constraint users_email_lowercase check (email = lower(email)),
    constraint users_email_length check (char_length(email) between 3 and 254),
    constraint users_password_hash_not_empty check (password_hash <> '')
);

alter table users enable row level security;

-- Nullable: devices registered before accounts existed are claimed by the first user.
alter table devices add column owner_id uuid references users (id) on delete cascade;

create index devices_owner_id_name_idx on devices (owner_id, name, id);
