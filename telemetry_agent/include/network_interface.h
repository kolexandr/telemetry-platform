#ifndef NETWORK_INTERFACE_H
#define NETWORK_INTERFACE_H

#include <net/if.h>
#include <stddef.h>
#include <stdint.h>

#include "config.h"

#define MAX_SAMPLE_INTERFACES 64

struct interface_counters {
    char name[IFNAMSIZ];
    uint64_t rx_bytes;
    uint64_t tx_bytes;
};

int network_read(const struct agent_config *config, struct interface_counters *interfaces, size_t max,
                 size_t *count);

#endif
