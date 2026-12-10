#include <dirent.h>
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "network_interface.h"

#define SYS_CLASS_NET "/sys/class/net"

static int read_number(const char *interface, const char *file_name, int base, unsigned long long *value){
    char path[256];
    char text[32];
    snprintf(path, sizeof(path), SYS_CLASS_NET "/%s/%s", interface, file_name);
    FILE *file = fopen(path, "r");
    if (file == NULL){
        return -1;
    }
    int ok = fgets(text, sizeof(text), file) != NULL;
    fclose(file);
    if (!ok){
        return -1;
    }
    char *end;
    errno = 0;
    *value = strtoull(text, &end, base);
    return errno == 0 && end != text ? 0 : -1;
}

static int wanted(const struct agent_config *config, const char *name){
    if (config->interface_count == 0){
        unsigned long long flags;
        return read_number(name, "flags", 16, &flags) == 0 && !(flags & IFF_LOOPBACK);
    }
    for (size_t i = 0; i < config->interface_count; i++){
        if (strcmp(config->interfaces[i], name) == 0){
            return 1;
        }
    }
    return 0;
}

static int by_name(const void *a, const void *b){
    return strcmp(((const struct interface_counters *)a)->name, ((const struct interface_counters *)b)->name);
}

int network_read(const struct agent_config *config, struct interface_counters *interfaces, size_t max,
                 size_t *count){
    *count = 0;
    DIR *directory = opendir(SYS_CLASS_NET);
    if (directory == NULL){
        return -1;
    }
    struct dirent *entry;
    while ((entry = readdir(directory)) != NULL && *count < max){
        const char *name = entry->d_name;
        if (name[0] == '.' || strlen(name) >= IFNAMSIZ || !wanted(config, name)){
            continue;
        }
        unsigned long long rx, tx;
        if (read_number(name, "statistics/rx_bytes", 10, &rx) != 0 ||
            read_number(name, "statistics/tx_bytes", 10, &tx) != 0){
            continue;
        }
        struct interface_counters *item = &interfaces[(*count)++];
        snprintf(item->name, sizeof(item->name), "%s", name);
        item->rx_bytes = rx;
        item->tx_bytes = tx;
    }
    closedir(directory);
    qsort(interfaces, *count, sizeof(*interfaces), by_name);
    return 0;
}
