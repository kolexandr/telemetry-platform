create table devices (
    id               uuid        primary key default gen_random_uuid(),
    name             text        not null,
    hostname         text,
    description      text,
    api_key_hash     text        not null,
    created_at       timestamptz not null default now(),
    last_received_at timestamptz,
    constraint devices_api_key_hash_key unique (api_key_hash)
);

-- Only the backend reads these tables; RLS without policies blocks Supabase's API roles.
alter table devices enable row level security;
