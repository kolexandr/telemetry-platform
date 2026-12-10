#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "log_utils.h"
#include "uploader.h"

#define MAX_BODY_BYTES (900 * 1024)
#define MAX_BATCHES_PER_TICK 20
#define MAX_BACKOFF_MS 300000u

enum outcome { SENT, RETRY_LATER, DROP_BATCH, RUN_MISSING };

static void now_mono(struct timespec *now){
    clock_gettime(CLOCK_MONOTONIC, now);
}

static void add_ms(struct timespec *time, unsigned int ms){
    time->tv_sec += ms / 1000;
    time->tv_nsec += (long)(ms % 1000) * 1000000L;
    if (time->tv_nsec >= 1000000000L){
        time->tv_sec++;
        time->tv_nsec -= 1000000000L;
    }
}

static int is_due(const struct timespec *now, const struct timespec *deadline){
    return now->tv_sec > deadline->tv_sec || (now->tv_sec == deadline->tv_sec && now->tv_nsec >= deadline->tv_nsec);
}

static enum outcome classify(int transport, const struct http_response *response, const char *what){
    if (transport != 0){
        log_warn("%s failed: %s", what, response->error);
        return RETRY_LATER;
    }
    long status = response->status;
    if (status >= 200 && status < 300){
        return SENT;
    }
    if (status == 404){
        log_warn("%s: run not found on the server; it will be created again", what);
        return RUN_MISSING;
    }
    if (status == 401 || status == 403){
        log_error("%s: HTTP %ld, check api_key: %s", what, status, response->body);
        return RETRY_LATER;
    }
    if (status == 408 || status == 429 || status >= 500){
        log_warn("%s: HTTP %ld, will retry", what, status);
        return RETRY_LATER;
    }
    log_error("%s: HTTP %ld rejected: %s", what, status, response->body);
    return DROP_BATCH;
}

static enum outcome create_run(struct uploader *uploader){
    char *body = payload_run(&uploader->run, uploader->config);
    if (body == NULL){
        log_error("Cannot build run payload");
        return RETRY_LATER;
    }
    struct http_response response;
    int transport = http_post_json(&uploader->http, "/api/v1/ingest/runs", body, &response);
    payload_free(body);
    enum outcome result = classify(transport, &response, "Creating run");
    if (result == SENT){
        uploader->run_created = 1;
        log_info("Run %s registered (HTTP %ld)", uploader->run.id, response.status);
        return SENT;
    }
    if (result == DROP_BATCH || result == RUN_MISSING){
        return RETRY_LATER;
    }
    return result;
}

static char *build_batch(const struct sample_buffer *buffer, unsigned int max_samples, size_t *taken){
    size_t capacity = 64;
    size_t count = 0;
    for (size_t i = 0; i < buffer->count && count < max_samples; i++){
        size_t length = strlen(sample_buffer_at(buffer, i)) + 1;
        if (count > 0 && capacity + length > MAX_BODY_BYTES){
            break;
        }
        capacity += length;
        count++;
    }
    char *body = malloc(capacity);
    if (body == NULL){
        return NULL;
    }
    char *cursor = body;
    cursor += sprintf(cursor, "{\"samples\":[");
    for (size_t i = 0; i < count; i++){
        const char *item = sample_buffer_at(buffer, i);
        size_t length = strlen(item);
        if (i > 0){
            *cursor++ = ',';
        }
        memcpy(cursor, item, length);
        cursor += length;
    }
    strcpy(cursor, "]}");
    *taken = count;
    return body;
}

static enum outcome send_batch(struct uploader *uploader){
    size_t taken = 0;
    char *body = build_batch(&uploader->buffer, uploader->config->max_batch_samples, &taken);
    if (body == NULL){
        log_error("Cannot allocate upload batch");
        return RETRY_LATER;
    }
    char path[128];
    snprintf(path, sizeof(path), "/api/v1/ingest/runs/%s/samples", uploader->run.id);
    struct http_response response;
    int transport = http_post_json(&uploader->http, path, body, &response);
    free(body);
    enum outcome result = classify(transport, &response, "Uploading samples");
    if (result == SENT){
        log_debug("Uploaded %zu samples: %s", taken, response.body);
        sample_buffer_pop(&uploader->buffer, taken);
    } else if (result == DROP_BATCH){
        log_error("Dropping %zu samples the server rejected", taken);
        sample_buffer_pop(&uploader->buffer, taken);
    } else if (result == RUN_MISSING){
        uploader->run_created = 0;
    }
    return result;
}

static enum outcome flush(struct uploader *uploader){
    if (!uploader->run_created){
        enum outcome created = create_run(uploader);
        if (created != SENT){
            return created;
        }
    }
    for (int batch = 0; batch < MAX_BATCHES_PER_TICK && uploader->buffer.count > 0; batch++){
        enum outcome result = send_batch(uploader);
        if (result == RETRY_LATER || result == RUN_MISSING){
            return RETRY_LATER;
        }
    }
    return SENT;
}

int uploader_init(struct uploader *uploader, const struct agent_config *config, const struct run_info *run){
    memset(uploader, 0, sizeof(*uploader));
    uploader->config = config;
    uploader->run = *run;
    if (sample_buffer_init(&uploader->buffer, config->max_buffered_samples) != 0){
        return -1;
    }
    if (http_client_init(&uploader->http, config->server_url, config->api_key, config->request_timeout_s) != 0){
        sample_buffer_free(&uploader->buffer);
        return -1;
    }
    now_mono(&uploader->next_attempt);
    return 0;
}

void uploader_add(struct uploader *uploader, char *sample_json){
    uint64_t dropped_before = uploader->buffer.dropped;
    sample_buffer_push(&uploader->buffer, sample_json);
    if (uploader->buffer.dropped != dropped_before && uploader->buffer.dropped % 100 == 1){
        log_warn("Upload buffer full (%zu samples); oldest samples are being dropped (%llu so far)",
                 uploader->buffer.capacity, (unsigned long long)uploader->buffer.dropped);
    }
}

void uploader_tick(struct uploader *uploader){
    struct timespec now;
    now_mono(&now);
    if (!is_due(&now, &uploader->next_attempt)){
        return;
    }
    enum outcome result = flush(uploader);
    now_mono(&now);
    uploader->next_attempt = now;
    if (result == SENT){
        if (uploader->failures > 0){
            log_info("Upload recovered after %u failed attempts", uploader->failures);
        }
        uploader->failures = 0;
        add_ms(&uploader->next_attempt, uploader->config->upload_interval_ms);
    } else {
        uploader->failures++;
        unsigned int shift = uploader->failures > 7 ? 7 : uploader->failures - 1;
        unsigned int backoff = 5000u << shift;
        add_ms(&uploader->next_attempt, backoff > MAX_BACKOFF_MS ? MAX_BACKOFF_MS : backoff);
    }
}

void uploader_shutdown(struct uploader *uploader){
    if (flush(uploader) != SENT && uploader->buffer.count > 0){
        log_warn("%zu samples could not be uploaded before exit", uploader->buffer.count);
    }
    if (uploader->run_created){
        struct timespec ended_at;
        clock_gettime(CLOCK_REALTIME, &ended_at);
        char *body = payload_finish(&ended_at);
        char path[128];
        snprintf(path, sizeof(path), "/api/v1/ingest/runs/%s/finish", uploader->run.id);
        struct http_response response;
        if (body != NULL && classify(http_post_json(&uploader->http, path, body, &response), &response,
                                     "Finishing run") == SENT){
            log_info("Run %s finished", uploader->run.id);
        }
        payload_free(body);
    }
    http_client_cleanup(&uploader->http);
    sample_buffer_free(&uploader->buffer);
}
