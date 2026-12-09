#include <stdio.h>
#include <time.h>

#include "metrics.h"
#include "payload.h"
#include "config.h"
#include "daemon.h"
#include "log_utils.h"
#include "signal_utils.h"

int main(int argc, char **argv){
    struct arguments arguments = {0};
    struct metrics metrics = {0};
    unsigned int interval;
    double previous_cpu = 0, previous_memory = 0;
    int have_previous = 0;

    config_parse(argc, argv, &arguments);
    if (arguments.daemon){
        daemonize();
    }
    configure_log();
    if (configure_signals() != 0){
        close_log();
        return 1;
    }
    interval = arguments.mode == MODE_FIXED ? 15 : 20;

    while(!is_interrupted()){
        struct timespec next_sample;
        clock_gettime(CLOCK_MONOTONIC, &next_sample);

        if (collect_metrics(&metrics) != 0){
            log_error("Unable to collect metrics");
        } else {
            print_metrics(&metrics);
            fflush(stdout);

            char *payload = metrics_to_payload(&metrics);
            if (payload == NULL){
                log_error("Failed to generate payload");
            } else {
                log_debug(payload);
                free_payload(payload);
            }

            if (arguments.mode == MODE_ADAPTIVE){
                double memory = metrics.ram_memory.total_ram == 0 ? 0 :
                    100.0 * (metrics.ram_memory.total_ram - metrics.ram_memory.free_ram) /
                    metrics.ram_memory.total_ram;
                double cpu = metrics.cpu_usage.cpu_percentage;

                // A rise of 20 percentage points speeds up sampling one step.
                if (have_previous && (cpu - previous_cpu >= 20.0 ||
                                      memory - previous_memory >= 20.0)){
                    interval = interval == 20 ? 10 : 5;
                } else if (have_previous){
                    interval = interval == 5 ? 10 : 20;
                }
                previous_cpu = cpu;
                previous_memory = memory;
                have_previous = 1;
            }
        }

        free_metrics(&metrics);
        if (is_interrupted()){
            break;
        }
        char message[64];
        snprintf(message, sizeof(message), "Next sample interval: %u s", interval);
        log_debug(message);

        // Include collection time in the interval (CPU sampling takes one second).
        next_sample.tv_sec += interval;
        clock_nanosleep(CLOCK_MONOTONIC, TIMER_ABSTIME, &next_sample, NULL);
    }

    log_info("The system shut down, safe exit");
    close_log();
    return 0;
}
