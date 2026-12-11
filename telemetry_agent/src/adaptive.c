#include "adaptive.h"

#define CPU_BUSY_PCT 50.0

unsigned int adaptive_interval_ms(const struct agent_config *config, const struct adaptive_state *state){
    if (config->mode == MODE_FIXED){
        return config->fixed_interval_ms;
    }
    return config->adaptive_intervals_ms[state->index];
}

void adaptive_update(const struct agent_config *config, struct adaptive_state *state, const struct sample *sample){
    double memory = memory_used_pct(&sample->memory);
    if (config->mode == MODE_ADAPTIVE && state->has_previous){
        int cpu_rose = sample->has_cpu && state->previous_has_cpu &&
            sample->cpu_usage_pct - state->previous_cpu_pct >= config->cpu_rise_threshold_pct;
        int memory_rose = memory - state->previous_memory_pct >= config->memory_rise_threshold_pct;
        if (cpu_rose || memory_rose){
            if (state->index + 1 < config->adaptive_interval_count){
                state->index++;
            }
        } else if (state->index > 0 && !(sample->has_cpu && sample->cpu_usage_pct >= CPU_BUSY_PCT)){
            state->index--;
        }
    }
    state->has_previous = 1;
    state->previous_has_cpu = sample->has_cpu;
    state->previous_cpu_pct = sample->cpu_usage_pct;
    state->previous_memory_pct = memory;
}
