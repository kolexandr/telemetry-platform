#include <stdio.h>
#include <string.h>

#include "http_client.h"

#ifndef AGENT_VERSION
#define AGENT_VERSION "dev"
#endif

static size_t collect_body(char *data, size_t size, size_t count, void *user_data){
    struct http_response *response = user_data;
    size_t bytes = size * count;
    size_t room = sizeof(response->body) - 1 - response->length;
    size_t copied = bytes < room ? bytes : room;
    memcpy(response->body + response->length, data, copied);
    response->length += copied;
    response->body[response->length] = '\0';
    return bytes;
}

int http_client_init(struct http_client *client, const char *base_url, const char *api_key, unsigned int timeout_s){
    memset(client, 0, sizeof(*client));
    snprintf(client->base_url, sizeof(client->base_url), "%s", base_url);
    client->curl = curl_easy_init();
    if (client->curl == NULL){
        return -1;
    }
    char authorization[192];
    snprintf(authorization, sizeof(authorization), "Authorization: Bearer %s", api_key);
    struct curl_slist *headers = NULL;
    const char *lines[] = {authorization, "Content-Type: application/json", "Accept: application/json"};
    for (size_t i = 0; i < sizeof(lines) / sizeof(lines[0]); i++){
        struct curl_slist *next = curl_slist_append(headers, lines[i]);
        if (next == NULL){
            curl_slist_free_all(headers);
            http_client_cleanup(client);
            return -1;
        }
        headers = next;
    }
    memset(authorization, 0, sizeof(authorization));
    client->headers = headers;

    CURL *curl = client->curl;
    curl_easy_setopt(curl, CURLOPT_HTTPHEADER, headers);
    curl_easy_setopt(curl, CURLOPT_USERAGENT, "telemetry-agent/" AGENT_VERSION);
    curl_easy_setopt(curl, CURLOPT_NOSIGNAL, 1L);
    curl_easy_setopt(curl, CURLOPT_CONNECTTIMEOUT, 5L);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT, (long)timeout_s);
    // Never follow redirects: the API key would be sent to wherever they point.
    curl_easy_setopt(curl, CURLOPT_FOLLOWLOCATION, 0L);
    curl_easy_setopt(curl, CURLOPT_PROTOCOLS_STR, "http,https");
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, collect_body);
    return 0;
}

int http_post_json(struct http_client *client, const char *path, const char *body, struct http_response *response){
    memset(response, 0, sizeof(*response));
    char url[1024];
    snprintf(url, sizeof(url), "%s%s", client->base_url, path);

    CURL *curl = client->curl;
    curl_easy_setopt(curl, CURLOPT_URL, url);
    curl_easy_setopt(curl, CURLOPT_POSTFIELDS, body);
    curl_easy_setopt(curl, CURLOPT_POSTFIELDSIZE_LARGE, (curl_off_t)strlen(body));
    curl_easy_setopt(curl, CURLOPT_WRITEDATA, response);
    curl_easy_setopt(curl, CURLOPT_ERRORBUFFER, response->error);

    CURLcode result = curl_easy_perform(curl);
    curl_easy_setopt(curl, CURLOPT_ERRORBUFFER, NULL);
    if (result != CURLE_OK){
        if (response->error[0] == '\0'){
            snprintf(response->error, sizeof(response->error), "%s", curl_easy_strerror(result));
        }
        return -1;
    }
    curl_easy_getinfo(curl, CURLINFO_RESPONSE_CODE, &response->status);
    return 0;
}

void http_client_cleanup(struct http_client *client){
    if (client->headers != NULL){
        curl_slist_free_all(client->headers);
        client->headers = NULL;
    }
    if (client->curl != NULL){
        curl_easy_cleanup(client->curl);
        client->curl = NULL;
    }
}
