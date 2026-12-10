#ifndef PAYLOAD_H
#define PAYLOAD_H

#include <stddef.h>
#include <time.h>

#include "config.h"
#include "sampler.h"

struct run_info {
    char id[37];
    struct timespec started_at;
    char name[101];
};

void format_utc(const struct timespec *time, char *buffer, size_t size);

char *payload_sample(const struct sample *sample);

char *payload_run(const struct run_info *run, const struct agent_config *config);

char *payload_finish(const struct timespec *ended_at);

void payload_free(char *payload);

#endif
