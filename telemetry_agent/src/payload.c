#include <cjson/cJSON.h>
#include <inttypes.h>
#include <stdio.h>

#include "payload.h"

#ifndef AGENT_VERSION
#define AGENT_VERSION "dev"
#endif

void format_utc(const struct timespec *time, char *buffer, size_t size){
    struct tm utc;
    gmtime_r(&time->tv_sec, &utc);
    size_t length = strftime(buffer, size, "%Y-%m-%dT%H:%M:%S", &utc);
    int millis = (int)(time->tv_nsec / 1000000) % 1000;
    snprintf(buffer + length, size - length, ".%03dZ", millis);
}

static int add_u64(cJSON *object, const char *name, uint64_t value){
    char text[24];
    snprintf(text, sizeof(text), "%" PRIu64, value);
    return cJSON_AddRawToObject(object, name, text) != NULL;
}

static int add_text_or_null(cJSON *object, const char *name, const char *value){
    return (value[0] == '\0' ? cJSON_AddNullToObject(object, name) : cJSON_AddStringToObject(object, name, value)) != NULL;
}

static char *print_and_delete(cJSON *root, int ok){
    char *text = ok ? cJSON_PrintUnformatted(root) : NULL;
    cJSON_Delete(root);
    return text;
}

char *payload_sample(const struct sample *sample){
    cJSON *root = cJSON_CreateObject();
    if (root == NULL){
        return NULL;
    }
    char measured_at[40];
    format_utc(&sample->measured_at, measured_at, sizeof(measured_at));
    const struct memory_info *memory = &sample->memory;

    int ok = add_u64(root, "sequenceNumber", sample->sequence_number) &&
        cJSON_AddStringToObject(root, "measuredAt", measured_at) != NULL &&
        add_u64(root, "elapsedMs", sample->elapsed_ms) &&
        (sample->has_interval ? add_u64(root, "intervalMs", sample->interval_ms)
                              : cJSON_AddNullToObject(root, "intervalMs") != NULL) &&
        (sample->has_cpu ? cJSON_AddNumberToObject(root, "cpuUsagePct", sample->cpu_usage_pct) != NULL
                         : cJSON_AddNullToObject(root, "cpuUsagePct") != NULL) &&
        add_u64(root, "memoryTotalBytes", memory->total_bytes) &&
        add_u64(root, "memoryFreeBytes", memory->free_bytes) &&
        (memory->has_available ? add_u64(root, "memoryAvailableBytes", memory->available_bytes)
                               : cJSON_AddNullToObject(root, "memoryAvailableBytes") != NULL) &&
        add_u64(root, "uptimeSeconds", sample->uptime_seconds);

    cJSON *interfaces = ok ? cJSON_AddArrayToObject(root, "interfaces") : NULL;
    ok = ok && interfaces != NULL;
    for (size_t i = 0; ok && i < sample->interface_count; i++){
        cJSON *item = cJSON_CreateObject();
        ok = item != NULL && cJSON_AddItemToArray(interfaces, item) &&
            cJSON_AddStringToObject(item, "name", sample->interfaces[i].name) != NULL &&
            add_u64(item, "rxBytes", sample->interfaces[i].rx_bytes) &&
            add_u64(item, "txBytes", sample->interfaces[i].tx_bytes);
    }
    return print_and_delete(root, ok);
}

static cJSON *run_config(const struct agent_config *config){
    cJSON *object = cJSON_CreateObject();
    if (object == NULL){
        return NULL;
    }
    int ok = cJSON_AddNumberToObject(object, "version", 1) != NULL;
    if (config->mode == MODE_FIXED){
        ok = ok && add_u64(object, "fixedIntervalMs", config->fixed_interval_ms) &&
            cJSON_AddNullToObject(object, "adaptive") != NULL;
    } else {
        cJSON *adaptive = NULL;
        cJSON *intervals = NULL;
        ok = ok && cJSON_AddNullToObject(object, "fixedIntervalMs") != NULL &&
            (adaptive = cJSON_AddObjectToObject(object, "adaptive")) != NULL &&
            (intervals = cJSON_AddArrayToObject(adaptive, "intervalsMs")) != NULL;
        for (size_t i = 0; ok && i < config->adaptive_interval_count; i++){
            cJSON *value = cJSON_CreateNumber(config->adaptive_intervals_ms[i]);
            ok = value != NULL && cJSON_AddItemToArray(intervals, value);
        }
        ok = ok && add_u64(adaptive, "initialIntervalMs", config->adaptive_intervals_ms[0]) &&
            cJSON_AddNumberToObject(adaptive, "cpuRiseThresholdPct", config->cpu_rise_threshold_pct) != NULL &&
            cJSON_AddNumberToObject(adaptive, "memoryRiseThresholdPct", config->memory_rise_threshold_pct) != NULL;
    }
    ok = ok && add_u64(object, "uploadIntervalMs", config->upload_interval_ms) &&
        add_u64(object, "maxBatchSamples", config->max_batch_samples);
    if (!ok){
        cJSON_Delete(object);
        return NULL;
    }
    return object;
}

char *payload_run(const struct run_info *run, const struct agent_config *config){
    cJSON *root = cJSON_CreateObject();
    if (root == NULL){
        return NULL;
    }
    char started_at[40];
    format_utc(&run->started_at, started_at, sizeof(started_at));
    cJSON *config_object = run_config(config);
    int ok = config_object != NULL && cJSON_AddItemToObject(root, "config", config_object);
    if (!ok){
        cJSON_Delete(config_object);
    }
    ok = ok && cJSON_AddStringToObject(root, "id", run->id) != NULL &&
        cJSON_AddStringToObject(root, "name", run->name) != NULL &&
        cJSON_AddStringToObject(root, "mode", config->mode == MODE_FIXED ? "fixed" : "adaptive") != NULL &&
        add_text_or_null(root, "scenario", config->scenario) &&
        cJSON_AddStringToObject(root, "agentVersion", AGENT_VERSION) != NULL &&
        cJSON_AddStringToObject(root, "startedAt", started_at) != NULL &&
        add_text_or_null(root, "notes", config->notes);
    return print_and_delete(root, ok);
}

char *payload_finish(const struct timespec *ended_at){
    cJSON *root = cJSON_CreateObject();
    if (root == NULL){
        return NULL;
    }
    char text[40];
    format_utc(ended_at, text, sizeof(text));
    return print_and_delete(root, cJSON_AddStringToObject(root, "endedAt", text) != NULL);
}

void payload_free(char *payload){
    cJSON_free(payload);
}
