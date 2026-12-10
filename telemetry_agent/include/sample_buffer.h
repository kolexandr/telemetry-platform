#ifndef SAMPLE_BUFFER_H
#define SAMPLE_BUFFER_H

#include <stddef.h>
#include <stdint.h>

struct sample_buffer {
    char **items;
    size_t capacity;
    size_t head;
    size_t count;
    uint64_t dropped;
};

int sample_buffer_init(struct sample_buffer *buffer, size_t capacity);

void sample_buffer_push(struct sample_buffer *buffer, char *item);

const char *sample_buffer_at(const struct sample_buffer *buffer, size_t index);

void sample_buffer_pop(struct sample_buffer *buffer, size_t count);

void sample_buffer_free(struct sample_buffer *buffer);

#endif
