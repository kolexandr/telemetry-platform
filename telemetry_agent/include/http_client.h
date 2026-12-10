#ifndef HTTP_CLIENT_H
#define HTTP_CLIENT_H

#include <curl/curl.h>
#include <stddef.h>

struct http_client {
    CURL *curl;
    struct curl_slist *headers;
    char base_url[512];
};

struct http_response {
    long status;
    char body[2048];
    size_t length;
    char error[CURL_ERROR_SIZE];
};

int http_client_init(struct http_client *client, const char *base_url, const char *api_key, unsigned int timeout_s);

int http_post_json(struct http_client *client, const char *path, const char *body, struct http_response *response);

void http_client_cleanup(struct http_client *client);

#endif
