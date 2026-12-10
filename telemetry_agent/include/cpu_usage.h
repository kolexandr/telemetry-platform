#ifndef CPU_USAGE_H
#define CPU_USAGE_H

#include <stdint.h>

struct cpu_time {
    uint64_t user;
    uint64_t nice;
    uint64_t system;
    uint64_t idle;
    uint64_t iowait;
    uint64_t irq;
    uint64_t softirq;
    uint64_t steal;
};

int cpu_read_times(struct cpu_time *times);

int cpu_usage_between(const struct cpu_time *previous, const struct cpu_time *current, double *percentage);

#endif
