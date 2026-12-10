#include <curl/curl.h>
#include <errno.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

#include "adaptive.h"
#include "config.h"
#include "log_utils.h"
#include "payload.h"
#include "sampler.h"
#include "signal_utils.h"
#include "uploader.h"
#include "uuid.h"

#define EXIT_CONFIG 2

static void add_ms(struct timespec *time, unsigned int ms){
    time->tv_sec += ms / 1000;
    time->tv_nsec += (long)(ms % 1000) * 1000000L;
    if (time->tv_nsec >= 1000000000L){
        time->tv_sec++;
        time->tv_nsec -= 1000000000L;
    }
}

static void sleep_until(const struct timespec *deadline){
    while (!is_interrupted() && clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, deadline, NULL) == EINTR){
    }
}

static int init_run(const struct agent_config *config, struct run_info *run){
    memset(run, 0, sizeof(*run));
    if (uuid_v4(run->id) != 0){
        return -1;
    }
    clock_gettime(CLOCK_REALTIME, &run->started_at);
    if (config->run_name[0] != '\0'){
        snprintf(run->name, sizeof(run->name), "%s", config->run_name);
    } else {
        char host[64] = "unknown-host";
        gethostname(host, sizeof(host) - 1);
        snprintf(run->name, sizeof(run->name), "%s on %s",
                 config->mode == MODE_FIXED ? "fixed" : "adaptive", host);
    }
    return 0;
}

int main(int argc, char **argv){
    if (argc > 2 || (argc == 2 && (strcmp(argv[1], "-h") == 0 || strcmp(argv[1], "--help") == 0))){
        fprintf(stderr, "usage: %s [config-file]\n"
                        "Default config: $CREDENTIALS_DIRECTORY/agent.conf, else /etc/telemetry-agent/agent.conf\n",
                argv[0]);
        return argc == 2 ? 0 : EXIT_CONFIG;
    }
    log_open();

    struct agent_config config;
    char error[512];
    const char *path = config_resolve_path(argc, argv);
    if (config_load(path, &config, error, sizeof(error)) != 0){
        log_error("Configuration error: %s", error);
        log_close();
        return EXIT_CONFIG;
    }
    log_set_level(config.log_level);
    if (configure_signals() != 0 || curl_global_init(CURL_GLOBAL_DEFAULT) != CURLE_OK){
        log_close();
        return 1;
    }

    struct run_info run;
    struct uploader uploader;
    if (init_run(&config, &run) != 0 || uploader_init(&uploader, &config, &run) != 0){
        log_error("Cannot initialise the agent");
        curl_global_cleanup();
        log_close();
        return 1;
    }
    log_info("Started run %s (%s mode) sending to %s", run.id,
             config.mode == MODE_FIXED ? "fixed" : "adaptive", config.server_url);

    struct timespec deadline;
    clock_gettime(CLOCK_MONOTONIC, &deadline);
    struct sampler sampler;
    sampler_init(&sampler, &deadline);
    struct adaptive_state adaptive = {0};
    uploader_tick(&uploader);

    // The first CPU reading needs a baseline, so the first sample is taken one second after start.
    add_ms(&deadline, 1000);
    while (!is_interrupted()){
        sleep_until(&deadline);
        if (is_interrupted()){
            break;
        }
        struct sample sample;
        if (sampler_collect(&sampler, &config, &sample) == 0){
            char *json = payload_sample(&sample);
            if (json == NULL){
                log_error("Cannot build sample payload");
            } else {
                uploader_add(&uploader, json);
            }
            adaptive_update(&config, &adaptive, &sample);
            log_debug("Sample %llu: cpu %.2f%%, next interval %u ms", (unsigned long long)sample.sequence_number,
                      sample.has_cpu ? sample.cpu_usage_pct : -1.0, adaptive_interval_ms(&config, &adaptive));
        }
        uploader_tick(&uploader);

        add_ms(&deadline, adaptive_interval_ms(&config, &adaptive));
        struct timespec now;
        clock_gettime(CLOCK_MONOTONIC, &now);
        if (now.tv_sec > deadline.tv_sec || (now.tv_sec == deadline.tv_sec && now.tv_nsec > deadline.tv_nsec)){
            deadline = now;
        }
    }

    log_info("Stopping: uploading remaining samples");
    uploader_shutdown(&uploader);
    curl_global_cleanup();
    log_close();
    return 0;
}
