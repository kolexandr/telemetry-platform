#ifndef SAMPLER_H
#define SAMPLER_H

#include <stdint.h>
#include <time.h>

#include "config.h"
#include "cpu_usage.h"
#include "memory_info.h"
#include "network_interface.h"

struct sample {
    uint64_t sequence_number;
    struct timespec measured_at;
    uint64_t elapsed_ms;
    int has_interval;
    uint64_t interval_ms;
    int has_cpu;
    double cpu_usage_pct;
    struct memory_info memory;
    uint64_t uptime_seconds;
    size_t interface_count;
    struct interface_counters interfaces[MAX_SAMPLE_INTERFACES];
};

struct sampler {
    struct timespec started_mono;
    struct timespec previous_mono;
    int has_previous;
    struct cpu_time previous_cpu;
    int has_previous_cpu;
    uint64_t next_sequence;
};

void sampler_init(struct sampler *sampler, const struct timespec *started_mono);

int sampler_collect(struct sampler *sampler, const struct agent_config *config, struct sample *sample);

uint64_t timespec_diff_ms(const struct timespec *later, const struct timespec *earlier);

#endif
