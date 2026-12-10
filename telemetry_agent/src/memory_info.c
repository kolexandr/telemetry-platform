#include <stdio.h>
#include <string.h>

#include "memory_info.h"

int memory_read(struct memory_info *memory){
    FILE *file = fopen("/proc/meminfo", "r");
    if (file == NULL){
        return -1;
    }
    char line[256];
    int found_total = 0, found_free = 0;
    memset(memory, 0, sizeof(*memory));
    while (fgets(line, sizeof(line), file) != NULL){
        unsigned long long kib;
        if (sscanf(line, "MemTotal: %llu kB", &kib) == 1){
            memory->total_bytes = (uint64_t)kib * 1024;
            found_total = 1;
        } else if (sscanf(line, "MemFree: %llu kB", &kib) == 1){
            memory->free_bytes = (uint64_t)kib * 1024;
            found_free = 1;
        } else if (sscanf(line, "MemAvailable: %llu kB", &kib) == 1){
            memory->available_bytes = (uint64_t)kib * 1024;
            memory->has_available = 1;
        }
    }
    fclose(file);
    if (!found_total || !found_free || memory->total_bytes == 0){
        return -1;
    }
    if (memory->free_bytes > memory->total_bytes){
        memory->free_bytes = memory->total_bytes;
    }
    if (memory->has_available && memory->available_bytes > memory->total_bytes){
        memory->available_bytes = memory->total_bytes;
    }
    return 0;
}

double memory_used_pct(const struct memory_info *memory){
    uint64_t unused = memory->has_available ? memory->available_bytes : memory->free_bytes;
    return 100.0 * (double)(memory->total_bytes - unused) / (double)memory->total_bytes;
}

int uptime_read(uint64_t *seconds){
    FILE *file = fopen("/proc/uptime", "r");
    if (file == NULL){
        return -1;
    }
    double uptime;
    int ok = fscanf(file, "%lf", &uptime) == 1 && uptime >= 0;
    fclose(file);
    if (!ok){
        return -1;
    }
    *seconds = (uint64_t)uptime;
    return 0;
}
