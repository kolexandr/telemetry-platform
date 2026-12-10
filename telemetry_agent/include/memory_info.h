#ifndef MEMORY_INFO_H
#define MEMORY_INFO_H

#include <stdint.h>

struct memory_info {
    uint64_t total_bytes;
    uint64_t free_bytes;
    uint64_t available_bytes;
    int has_available;
};

int memory_read(struct memory_info *memory);

double memory_used_pct(const struct memory_info *memory);

int uptime_read(uint64_t *seconds);

#endif
