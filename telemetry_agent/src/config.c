#include <ctype.h>
#include <errno.h>
#include <limits.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/stat.h>
#include <syslog.h>

#include "config.h"

#ifndef AGENT_CONFIG_DIR
#define AGENT_CONFIG_DIR "/etc/telemetry-agent"
#endif

void config_defaults(struct agent_config *config){
    memset(config, 0, sizeof(*config));
    config->mode = MODE_FIXED;
    config->fixed_interval_ms = 15000;
    config->adaptive_intervals_ms[0] = 20000;
    config->adaptive_intervals_ms[1] = 10000;
    config->adaptive_intervals_ms[2] = 5000;
    config->adaptive_interval_count = 3;
    config->cpu_rise_threshold_pct = 20.0;
    config->memory_rise_threshold_pct = 20.0;
    config->upload_interval_ms = 60000;
    config->max_batch_samples = 500;
    config->max_buffered_samples = 5000;
    config->request_timeout_s = 10;
    config->log_level = LOG_INFO;
}

const char *config_resolve_path(int argc, char **argv){
    static char credential_path[PATH_MAX];
    if (argc > 1){
        return argv[1];
    }
    const char *credentials = getenv("CREDENTIALS_DIRECTORY");
    if (credentials != NULL && credentials[0] != '\0'){
        snprintf(credential_path, sizeof(credential_path), "%s/agent.conf", credentials);
        return credential_path;
    }
    return AGENT_CONFIG_DIR "/agent.conf";
}

static char *trim(char *text){
    while (isspace((unsigned char)*text)){
        text++;
    }
    char *end = text + strlen(text);
    while (end > text && isspace((unsigned char)end[-1])){
        *--end = '\0';
    }
    return text;
}

static int parse_seconds(const char *value, unsigned int min_s, unsigned int max_s, unsigned int *ms){
    char *end;
    errno = 0;
    unsigned long seconds = strtoul(value, &end, 10);
    if (errno != 0 || end == value || *end != '\0' || value[0] == '-' || seconds < min_s || seconds > max_s){
        return -1;
    }
    *ms = (unsigned int)(seconds * 1000);
    return 0;
}

static int parse_uint(const char *value, unsigned int min, unsigned int max, unsigned int *out){
    char *end;
    errno = 0;
    unsigned long number = strtoul(value, &end, 10);
    if (errno != 0 || end == value || *end != '\0' || value[0] == '-' || number < min || number > max){
        return -1;
    }
    *out = (unsigned int)number;
    return 0;
}

static int parse_percent(const char *value, double *out){
    char *end;
    errno = 0;
    double number = strtod(value, &end);
    if (errno != 0 || end == value || *end != '\0' || !(number > 0.0) || number > 100.0){
        return -1;
    }
    *out = number;
    return 0;
}

static int parse_intervals(char *value, struct agent_config *config){
    size_t count = 0;
    char *saveptr = NULL;
    for (char *item = strtok_r(value, ",", &saveptr); item != NULL; item = strtok_r(NULL, ",", &saveptr)){
        if (count == CONFIG_MAX_INTERVALS){
            return -1;
        }
        unsigned int ms;
        if (parse_seconds(trim(item), 1, 86400, &ms) != 0){
            return -1;
        }
        if (count > 0 && ms >= config->adaptive_intervals_ms[count - 1]){
            return -1;
        }
        config->adaptive_intervals_ms[count++] = ms;
    }
    if (count == 0){
        return -1;
    }
    config->adaptive_interval_count = count;
    return 0;
}

static int parse_interfaces(char *value, struct agent_config *config){
    size_t count = 0;
    char *saveptr = NULL;
    for (char *item = strtok_r(value, ",", &saveptr); item != NULL; item = strtok_r(NULL, ",", &saveptr)){
        char *name = trim(item);
        if (name[0] == '\0'){
            continue;
        }
        if (count == CONFIG_MAX_INTERFACES || strlen(name) >= IFNAMSIZ){
            return -1;
        }
        snprintf(config->interfaces[count++], IFNAMSIZ, "%s", name);
    }
    config->interface_count = count;
    return 0;
}

static int parse_log_level(const char *value, int *level){
    static const struct { const char *name; int level; } levels[] = {
        {"error", LOG_ERR}, {"warning", LOG_WARNING}, {"info", LOG_INFO}, {"debug", LOG_DEBUG},
    };
    for (size_t i = 0; i < sizeof(levels) / sizeof(levels[0]); i++){
        if (strcasecmp(value, levels[i].name) == 0){
            *level = levels[i].level;
            return 0;
        }
    }
    return -1;
}

static int copy_text(const char *value, char *target, size_t size){
    if (strlen(value) >= size){
        return -1;
    }
    snprintf(target, size, "%s", value);
    return 0;
}

static int apply(struct agent_config *config, const char *key, char *value){
    if (strcmp(key, "server_url") == 0){
        if (strncmp(value, "http://", 7) != 0 && strncmp(value, "https://", 8) != 0){
            return -1;
        }
        if (copy_text(value, config->server_url, sizeof(config->server_url)) != 0){
            return -1;
        }
        size_t length = strlen(config->server_url);
        while (length > 0 && config->server_url[length - 1] == '/'){
            config->server_url[--length] = '\0';
        }
        return 0;
    }
    if (strcmp(key, "api_key") == 0){
        return value[0] == '\0' ? -1 : copy_text(value, config->api_key, sizeof(config->api_key));
    }
    if (strcmp(key, "mode") == 0){
        if (strcmp(value, "fixed") == 0){
            config->mode = MODE_FIXED;
        } else if (strcmp(value, "adaptive") == 0){
            config->mode = MODE_ADAPTIVE;
        } else {
            return -1;
        }
        return 0;
    }
    if (strcmp(key, "fixed_interval") == 0){
        return parse_seconds(value, 1, 86400, &config->fixed_interval_ms);
    }
    if (strcmp(key, "adaptive_intervals") == 0){
        return parse_intervals(value, config);
    }
    if (strcmp(key, "cpu_rise_threshold") == 0){
        return parse_percent(value, &config->cpu_rise_threshold_pct);
    }
    if (strcmp(key, "memory_rise_threshold") == 0){
        return parse_percent(value, &config->memory_rise_threshold_pct);
    }
    if (strcmp(key, "upload_interval") == 0){
        return parse_seconds(value, 1, 86400, &config->upload_interval_ms);
    }
    if (strcmp(key, "max_batch_samples") == 0){
        return parse_uint(value, 1, 500, &config->max_batch_samples);
    }
    if (strcmp(key, "max_buffered_samples") == 0){
        return parse_uint(value, 1, 1000000, &config->max_buffered_samples);
    }
    if (strcmp(key, "request_timeout") == 0){
        return parse_uint(value, 1, 300, &config->request_timeout_s);
    }
    if (strcmp(key, "run_name") == 0){
        return copy_text(value, config->run_name, sizeof(config->run_name));
    }
    if (strcmp(key, "scenario") == 0){
        return copy_text(value, config->scenario, sizeof(config->scenario));
    }
    if (strcmp(key, "notes") == 0){
        return copy_text(value, config->notes, sizeof(config->notes));
    }
    if (strcmp(key, "interfaces") == 0){
        return parse_interfaces(value, config);
    }
    if (strcmp(key, "log_level") == 0){
        return parse_log_level(value, &config->log_level);
    }
    return -2;
}

int config_load(const char *path, struct agent_config *config, char *error, size_t error_size){
    config_defaults(config);
    FILE *file = fopen(path, "r");
    if (file == NULL){
        snprintf(error, error_size, "cannot open %s: %s", path, strerror(errno));
        return -1;
    }
    struct stat info;
    if (fstat(fileno(file), &info) == 0 && (info.st_mode & S_IROTH)){
        syslog(LOG_WARNING, "%s is world-readable but contains the API key; chmod 600 it", path);
    }

    char line[2048];
    int line_number = 0;
    int result = 0;
    while (fgets(line, sizeof(line), file) != NULL){
        line_number++;
        if (strchr(line, '\n') == NULL && !feof(file)){
            snprintf(error, error_size, "%s:%d: line is too long", path, line_number);
            result = -1;
            break;
        }
        char *text = trim(line);
        if (text[0] == '\0' || text[0] == '#' || text[0] == ';'){
            continue;
        }
        char *equals = strchr(text, '=');
        if (equals == NULL){
            snprintf(error, error_size, "%s:%d: expected key = value", path, line_number);
            result = -1;
            break;
        }
        *equals = '\0';
        char *key = trim(text);
        char *value = trim(equals + 1);
        int applied = apply(config, key, value);
        if (applied == -2){
            snprintf(error, error_size, "%s:%d: unknown key '%s'", path, line_number, key);
            result = -1;
            break;
        }
        if (applied != 0){
            snprintf(error, error_size, "%s:%d: invalid value for '%s'", path, line_number, key);
            result = -1;
            break;
        }
    }
    fclose(file);
    if (result != 0){
        return result;
    }
    if (config->server_url[0] == '\0' || config->api_key[0] == '\0'){
        snprintf(error, error_size, "%s: server_url and api_key are required", path);
        return -1;
    }
    return 0;
}
