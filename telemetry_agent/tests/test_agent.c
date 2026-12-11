#include <cjson/cJSON.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#include "adaptive.h"
#include "config.h"
#include "cpu_usage.h"
#include "payload.h"
#include "sample_buffer.h"
#include "uuid.h"

static int failures = 0;

#define CHECK(condition)                                                     \
    do {                                                                     \
        if (!(condition)){                                                   \
            fprintf(stderr, "%s:%d: CHECK failed: %s\n", __FILE__, __LINE__, #condition); \
            failures++;                                                      \
        }                                                                    \
    } while (0)

static int load_text(const char *text, struct agent_config *config, char *error, size_t size){
    char path[] = "/tmp/agent-test-XXXXXX";
    int fd = mkstemp(path);
    if (fd < 0){
        return -99;
    }
    if (write(fd, text, strlen(text)) != (ssize_t)strlen(text)){
        close(fd);
        unlink(path);
        return -99;
    }
    close(fd);
    int result = config_load(path, config, error, size);
    unlink(path);
    return result;
}

static void test_config(void){
    struct agent_config config;
    char error[512];
    CHECK(load_text("server_url = https://example.com/ \napi_key = tlm_x\nmode = adaptive\n"
                    "adaptive_intervals = 30, 10 ,2\nupload_interval = 5\ninterfaces = eth0, wlan0\n"
                    "# comment\n\nlog_level = debug\n", &config, error, sizeof(error)) == 0);
    CHECK(strcmp(config.server_url, "https://example.com") == 0);
    CHECK(config.mode == MODE_ADAPTIVE);
    CHECK(config.adaptive_interval_count == 3 && config.adaptive_intervals_ms[2] == 2000);
    CHECK(config.upload_interval_ms == 5000);
    CHECK(config.interface_count == 2 && strcmp(config.interfaces[1], "wlan0") == 0);
    CHECK(config.fixed_interval_ms == 15000 && config.max_batch_samples == 500);

    CHECK(load_text("server_url = https://x\n", &config, error, sizeof(error)) != 0);
    CHECK(strstr(error, "required") != NULL);
    CHECK(load_text("server_url = ftp://x\napi_key = k\n", &config, error, sizeof(error)) != 0);
    CHECK(load_text("server_url = http://x\napi_key = k\nmode = fast\n", &config, error, sizeof(error)) != 0);
    CHECK(load_text("server_url = http://x\napi_key = k\nadaptive_intervals = 5, 10\n", &config, error,
                    sizeof(error)) != 0);
    CHECK(load_text("server_url = http://x\napi_key = k\nmax_batch_samples = 501\n", &config, error,
                    sizeof(error)) != 0);
    CHECK(load_text("server_url = http://x\napi_key = k\nmodee = fixed\n", &config, error, sizeof(error)) != 0);
    CHECK(strstr(error, ":3: unknown key 'modee'") != NULL);
}

static struct sample sample_with(double cpu, uint64_t free_bytes){
    struct sample sample;
    memset(&sample, 0, sizeof(sample));
    sample.has_cpu = 1;
    sample.cpu_usage_pct = cpu;
    sample.memory.total_bytes = 1000;
    sample.memory.free_bytes = free_bytes;
    return sample;
}

static void test_adaptive(void){
    struct agent_config config;
    config_defaults(&config);
    config.mode = MODE_ADAPTIVE;
    struct adaptive_state state = {0};
    struct sample samples[] = {sample_with(5, 900), sample_with(30, 900), sample_with(55, 900),
                               sample_with(80, 900), sample_with(80, 900), sample_with(80, 500),
                               sample_with(10, 500), sample_with(10, 500)};
    unsigned int expected[] = {20000, 10000, 5000, 5000, 5000, 5000, 10000, 20000};
    for (size_t i = 0; i < sizeof(samples) / sizeof(samples[0]); i++){
        adaptive_update(&config, &state, &samples[i]);
        CHECK(adaptive_interval_ms(&config, &state) == expected[i]);
    }

    config.mode = MODE_FIXED;
    struct adaptive_state fixed = {0};
    adaptive_update(&config, &fixed, &samples[0]);
    adaptive_update(&config, &fixed, &samples[3]);
    CHECK(adaptive_interval_ms(&config, &fixed) == 15000);

    config.mode = MODE_ADAPTIVE;
    struct adaptive_state no_cpu = {0};
    struct sample missing = sample_with(0, 900);
    missing.has_cpu = 0;
    adaptive_update(&config, &no_cpu, &missing);
    adaptive_update(&config, &no_cpu, &samples[3]);
    CHECK(adaptive_interval_ms(&config, &no_cpu) == 20000);
}

static void test_sample_payload(void){
    struct sample sample;
    memset(&sample, 0, sizeof(sample));
    sample.sequence_number = 7;
    sample.measured_at.tv_sec = 1796889600;
    sample.measured_at.tv_nsec = 120000000;
    sample.elapsed_ms = 105000;
    sample.memory.total_bytes = 8ULL << 30;
    sample.memory.free_bytes = 1ULL << 30;
    sample.uptime_seconds = 86400;
    sample.interface_count = 1;
    snprintf(sample.interfaces[0].name, IFNAMSIZ, "eth0");
    sample.interfaces[0].rx_bytes = 9007199254740993ULL;
    sample.interfaces[0].tx_bytes = 5;

    char *json = payload_sample(&sample);
    CHECK(json != NULL);
    CHECK(strstr(json, "\"rxBytes\":9007199254740993") != NULL);
    cJSON *root = cJSON_Parse(json);
    CHECK(root != NULL);
    CHECK(cJSON_GetObjectItem(root, "sequenceNumber")->valuedouble == 7);
    CHECK(strcmp(cJSON_GetObjectItem(root, "measuredAt")->valuestring, "2026-12-10T08:00:00.120Z") == 0);
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(root, "intervalMs")));
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(root, "cpuUsagePct")));
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(root, "memoryAvailableBytes")));
    CHECK(cJSON_GetObjectItem(root, "memoryTotalBytes")->valuedouble == 8589934592.0);
    CHECK(cJSON_GetArraySize(cJSON_GetObjectItem(root, "interfaces")) == 1);
    const char *keys[] = {"sequenceNumber", "measuredAt", "elapsedMs", "intervalMs", "cpuUsagePct",
                          "memoryTotalBytes", "memoryFreeBytes", "memoryAvailableBytes", "uptimeSeconds",
                          "interfaces"};
    CHECK(cJSON_GetArraySize(root) == (int)(sizeof(keys) / sizeof(keys[0])));
    for (size_t i = 0; i < sizeof(keys) / sizeof(keys[0]); i++){
        CHECK(cJSON_HasObjectItem(root, keys[i]));
    }
    cJSON_Delete(root);
    payload_free(json);

    sample.has_interval = 1;
    sample.interval_ms = 15002;
    sample.has_cpu = 1;
    sample.cpu_usage_pct = 12.5;
    json = payload_sample(&sample);
    CHECK(strstr(json, "\"intervalMs\":15002") != NULL && strstr(json, "\"cpuUsagePct\":12.5") != NULL);
    payload_free(json);
}

static void test_run_payload(void){
    struct agent_config config;
    config_defaults(&config);
    struct run_info run = {.id = "0b8e5e1a-8a77-4c55-bb0b-0ef3c2a4f6d0", .name = "fixed on pi"};
    run.started_at.tv_sec = 1796889605;

    char *json = payload_run(&run, &config);
    cJSON *root = cJSON_Parse(json);
    CHECK(strcmp(cJSON_GetObjectItem(root, "mode")->valuestring, "fixed") == 0);
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(root, "scenario")));
    CHECK(strcmp(cJSON_GetObjectItem(root, "startedAt")->valuestring, "2026-12-10T08:00:05.000Z") == 0);
    cJSON *run_config = cJSON_GetObjectItem(root, "config");
    CHECK(cJSON_GetObjectItem(run_config, "version")->valuedouble == 1);
    CHECK(cJSON_GetObjectItem(run_config, "fixedIntervalMs")->valuedouble == 15000);
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(run_config, "adaptive")));
    cJSON_Delete(root);
    payload_free(json);

    config.mode = MODE_ADAPTIVE;
    json = payload_run(&run, &config);
    root = cJSON_Parse(json);
    run_config = cJSON_GetObjectItem(root, "config");
    cJSON *adaptive = cJSON_GetObjectItem(run_config, "adaptive");
    CHECK(cJSON_IsNull(cJSON_GetObjectItem(run_config, "fixedIntervalMs")));
    CHECK(cJSON_GetArraySize(cJSON_GetObjectItem(adaptive, "intervalsMs")) == 3);
    CHECK(cJSON_GetObjectItem(adaptive, "initialIntervalMs")->valuedouble == 20000);
    CHECK(cJSON_GetObjectItem(adaptive, "cpuRiseThresholdPct")->valuedouble == 20.0);
    cJSON_Delete(root);
    payload_free(json);
}

static void test_cpu_usage(void){
    struct cpu_time a = {100, 0, 100, 800, 0, 0, 0, 0};
    struct cpu_time b = {150, 0, 150, 900, 0, 0, 0, 0};
    double pct = -1;
    CHECK(cpu_usage_between(&a, &b, &pct) == 0 && pct == 50.0);
    CHECK(cpu_usage_between(&b, &a, &pct) != 0);
    CHECK(cpu_usage_between(&a, &a, &pct) != 0);
}

static char *copy(const char *text){
    char *result = cJSON_malloc(strlen(text) + 1);
    strcpy(result, text);
    return result;
}

static void test_sample_buffer(void){
    struct sample_buffer buffer;
    CHECK(sample_buffer_init(&buffer, 2) == 0);
    sample_buffer_push(&buffer, copy("a"));
    sample_buffer_push(&buffer, copy("b"));
    sample_buffer_push(&buffer, copy("c"));
    CHECK(buffer.count == 2 && buffer.dropped == 1);
    CHECK(strcmp(sample_buffer_at(&buffer, 0), "b") == 0 && strcmp(sample_buffer_at(&buffer, 1), "c") == 0);
    sample_buffer_pop(&buffer, 1);
    CHECK(buffer.count == 1 && strcmp(sample_buffer_at(&buffer, 0), "c") == 0);
    sample_buffer_free(&buffer);
}

static void test_uuid(void){
    char a[37], b[37];
    CHECK(uuid_v4(a) == 0 && uuid_v4(b) == 0);
    CHECK(strlen(a) == 36 && a[14] == '4' && strchr("89ab", a[19]) != NULL && strcmp(a, b) != 0);
}

int main(void){
    test_config();
    test_adaptive();
    test_sample_payload();
    test_run_payload();
    test_cpu_usage();
    test_sample_buffer();
    test_uuid();
    if (failures > 0){
        fprintf(stderr, "%d check(s) failed\n", failures);
        return 1;
    }
    puts("all agent tests passed");
    return 0;
}
