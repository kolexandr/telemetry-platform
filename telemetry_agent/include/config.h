#ifndef CONFIG_H
#define CONFIG_H

#include <net/if.h>
#include <stddef.h>

#define CONFIG_MAX_INTERVALS 8
#define CONFIG_MAX_INTERFACES 16

enum sampling_mode {
    MODE_FIXED,
    MODE_ADAPTIVE
};

struct agent_config {
    char server_url[512];
    char api_key[128];
    enum sampling_mode mode;
    unsigned int fixed_interval_ms;
    unsigned int adaptive_intervals_ms[CONFIG_MAX_INTERVALS];
    size_t adaptive_interval_count;
    double cpu_rise_threshold_pct;
    double memory_rise_threshold_pct;
    unsigned int upload_interval_ms;
    unsigned int max_batch_samples;
    unsigned int max_buffered_samples;
    unsigned int request_timeout_s;
    char run_name[101];
    char scenario[101];
    char notes[1001];
    char interfaces[CONFIG_MAX_INTERFACES][IFNAMSIZ];
    size_t interface_count;
    int log_level;
};

void config_defaults(struct agent_config *config);

int config_load(const char *path, struct agent_config *config, char *error, size_t error_size);

const char *config_resolve_path(int argc, char **argv);

#endif
