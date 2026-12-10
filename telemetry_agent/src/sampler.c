#include <string.h>

#include "log_utils.h"
#include "sampler.h"

uint64_t timespec_diff_ms(const struct timespec *later, const struct timespec *earlier){
    int64_t ns = (int64_t)(later->tv_sec - earlier->tv_sec) * 1000000000LL + (later->tv_nsec - earlier->tv_nsec);
    return ns <= 0 ? 0 : (uint64_t)((ns + 500000) / 1000000);
}

void sampler_init(struct sampler *sampler, const struct timespec *started_mono){
    memset(sampler, 0, sizeof(*sampler));
    sampler->started_mono = *started_mono;
    sampler->has_previous_cpu = cpu_read_times(&sampler->previous_cpu) == 0;
}

int sampler_collect(struct sampler *sampler, const struct agent_config *config, struct sample *sample){
    struct timespec now_mono;
    memset(sample, 0, sizeof(*sample));
    clock_gettime(CLOCK_MONOTONIC, &now_mono);
    clock_gettime(CLOCK_REALTIME, &sample->measured_at);

    if (memory_read(&sample->memory) != 0 || uptime_read(&sample->uptime_seconds) != 0){
        log_error("Cannot read memory or uptime; sample skipped");
        return -1;
    }

    struct cpu_time cpu;
    if (cpu_read_times(&cpu) == 0){
        if (sampler->has_previous_cpu &&
            cpu_usage_between(&sampler->previous_cpu, &cpu, &sample->cpu_usage_pct) == 0){
            sample->has_cpu = 1;
        }
        sampler->previous_cpu = cpu;
        sampler->has_previous_cpu = 1;
    } else {
        log_warn("Cannot read /proc/stat; CPU usage sent as null");
    }

    if (network_read(config, sample->interfaces, MAX_SAMPLE_INTERFACES, &sample->interface_count) != 0){
        log_warn("Cannot read network interfaces");
    }

    sample->elapsed_ms = timespec_diff_ms(&now_mono, &sampler->started_mono);
    if (sampler->has_previous){
        uint64_t interval = timespec_diff_ms(&now_mono, &sampler->previous_mono);
        sample->has_interval = 1;
        sample->interval_ms = interval == 0 ? 1 : interval;
    }
    sampler->previous_mono = now_mono;
    sampler->has_previous = 1;
    sample->sequence_number = sampler->next_sequence++;
    return 0;
}
