create table samples (
    id                     bigint generated always as identity primary key,
    run_id                 uuid             not null references collection_runs (id),
    sequence_number        bigint           not null,
    measured_at            timestamptz      not null,
    received_at            timestamptz      not null,
    elapsed_ms             bigint           not null,
    interval_ms            bigint,
    cpu_usage_pct          double precision,
    memory_total_bytes     bigint           not null,
    memory_free_bytes      bigint           not null,
    memory_available_bytes bigint,
    uptime_seconds         bigint           not null,
    constraint samples_run_id_sequence_number_key unique (run_id, sequence_number),
    constraint samples_sequence_number_check check (sequence_number >= 0),
    constraint samples_elapsed_ms_check check (elapsed_ms >= 0),
    constraint samples_interval_ms_check check (interval_ms is null or interval_ms > 0),
    constraint samples_cpu_usage_pct_check check (cpu_usage_pct is null or cpu_usage_pct between 0 and 100),
    constraint samples_memory_total_bytes_check check (memory_total_bytes >= 0),
    constraint samples_memory_free_bytes_check check (memory_free_bytes between 0 and memory_total_bytes),
    constraint samples_memory_available_bytes_check check (
        memory_available_bytes is null or memory_available_bytes between 0 and memory_total_bytes),
    constraint samples_uptime_seconds_check check (uptime_seconds >= 0)
);

create index samples_run_id_measured_at_idx on samples (run_id, measured_at);
create index samples_run_id_elapsed_ms_idx on samples (run_id, elapsed_ms);

create table sample_interfaces (
    sample_id      bigint not null references samples (id) on delete cascade,
    interface_name text   not null,
    rx_bytes       bigint not null,
    tx_bytes       bigint not null,
    constraint sample_interfaces_pkey primary key (sample_id, interface_name),
    constraint sample_interfaces_interface_name_check check (char_length(interface_name) between 1 and 64),
    constraint sample_interfaces_rx_bytes_check check (rx_bytes >= 0),
    constraint sample_interfaces_tx_bytes_check check (tx_bytes >= 0)
);

alter table samples enable row level security;
alter table sample_interfaces enable row level security;
