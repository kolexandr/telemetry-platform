#include <stdlib.h>

#include "payload.h"
#include "sample_buffer.h"

int sample_buffer_init(struct sample_buffer *buffer, size_t capacity){
    buffer->items = calloc(capacity, sizeof(char *));
    buffer->capacity = buffer->items == NULL ? 0 : capacity;
    buffer->head = 0;
    buffer->count = 0;
    buffer->dropped = 0;
    return buffer->items == NULL ? -1 : 0;
}

void sample_buffer_push(struct sample_buffer *buffer, char *item){
    if (buffer->count == buffer->capacity){
        sample_buffer_pop(buffer, 1);
        buffer->dropped++;
    }
    buffer->items[(buffer->head + buffer->count) % buffer->capacity] = item;
    buffer->count++;
}

const char *sample_buffer_at(const struct sample_buffer *buffer, size_t index){
    return index < buffer->count ? buffer->items[(buffer->head + index) % buffer->capacity] : NULL;
}

void sample_buffer_pop(struct sample_buffer *buffer, size_t count){
    for (size_t i = 0; i < count && buffer->count > 0; i++){
        payload_free(buffer->items[buffer->head]);
        buffer->items[buffer->head] = NULL;
        buffer->head = (buffer->head + 1) % buffer->capacity;
        buffer->count--;
    }
}

void sample_buffer_free(struct sample_buffer *buffer){
    sample_buffer_pop(buffer, buffer->count);
    free(buffer->items);
    buffer->items = NULL;
    buffer->capacity = 0;
}
