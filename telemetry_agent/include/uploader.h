#ifndef UPLOADER_H
#define UPLOADER_H

#include <time.h>

#include "config.h"
#include "http_client.h"
#include "payload.h"
#include "sample_buffer.h"

struct uploader {
    const struct agent_config *config;
    struct http_client http;
    struct run_info run;
    int run_created;
    struct sample_buffer buffer;
    struct timespec next_attempt;
    unsigned int failures;
};

int uploader_init(struct uploader *uploader, const struct agent_config *config, const struct run_info *run);

void uploader_add(struct uploader *uploader, char *sample_json);

void uploader_tick(struct uploader *uploader);

void uploader_shutdown(struct uploader *uploader);

#endif
