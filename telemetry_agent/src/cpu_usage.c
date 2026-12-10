#include <math.h>
#include <stdio.h>

#include "cpu_usage.h"

int cpu_read_times(struct cpu_time *times){
    FILE *file = fopen("/proc/stat", "r");
    if (file == NULL){
        return -1;
    }
    char line[512];
    unsigned long long user, nice, system, idle, iowait, irq, softirq, steal;
    int ok = fgets(line, sizeof(line), file) != NULL &&
        sscanf(line, "cpu %llu %llu %llu %llu %llu %llu %llu %llu",
               &user, &nice, &system, &idle, &iowait, &irq, &softirq, &steal) == 8;
    fclose(file);
    if (!ok){
        return -1;
    }
    *times = (struct cpu_time){user, nice, system, idle, iowait, irq, softirq, steal};
    return 0;
}

static uint64_t total_of(const struct cpu_time *t){
    return t->user + t->nice + t->system + t->idle + t->iowait + t->irq + t->softirq + t->steal;
}

int cpu_usage_between(const struct cpu_time *previous, const struct cpu_time *current, double *percentage){
    uint64_t previous_total = total_of(previous);
    uint64_t current_total = total_of(current);
    uint64_t previous_idle = previous->idle + previous->iowait;
    uint64_t current_idle = current->idle + current->iowait;
    if (current_total <= previous_total || current_idle < previous_idle){
        return -1;
    }
    uint64_t total_delta = current_total - previous_total;
    uint64_t idle_delta = current_idle - previous_idle;
    if (idle_delta > total_delta){
        return -1;
    }
    double value = 100.0 * (double)(total_delta - idle_delta) / (double)total_delta;
    *percentage = round(value * 100.0) / 100.0;
    return 0;
}
