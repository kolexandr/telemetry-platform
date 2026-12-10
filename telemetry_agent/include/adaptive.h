#ifndef ADAPTIVE_H
#define ADAPTIVE_H

#include <stddef.h>

#include "config.h"
#include "sampler.h"

struct adaptive_state {
    size_t index;
    int has_previous;
    int previous_has_cpu;
    double previous_cpu_pct;
    double previous_memory_pct;
};

unsigned int adaptive_interval_ms(const struct agent_config *config, const struct adaptive_state *state);

void adaptive_update(const struct agent_config *config, struct adaptive_state *state, const struct sample *sample);

#endif
