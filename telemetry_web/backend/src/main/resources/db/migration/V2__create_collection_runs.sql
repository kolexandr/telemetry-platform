create table collection_runs (
    id            uuid        primary key,
    device_id     uuid        not null references devices (id),
    name          text        not null,
    mode          text        not null,
    scenario      text,
    config        jsonb       not null,
    agent_version text,
    started_at    timestamptz not null,
    ended_at      timestamptz,
    notes         text,
    constraint collection_runs_mode_check check (mode in ('fixed', 'adaptive')),
    constraint collection_runs_config_object_check check (jsonb_typeof(config) = 'object'),
    constraint collection_runs_ended_after_started_check check (ended_at is null or ended_at >= started_at)
);

create index collection_runs_device_id_started_at_idx on collection_runs (device_id, started_at);

alter table collection_runs enable row level security;
