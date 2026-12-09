#include <stdlib.h>
#include <argp.h>
#include <string.h>
#include "config.h"

static char doc[] = "Print system metrics and keep diagnostic logs in syslog";

static struct argp_option options[] = {
    {"mode", 'm', "fixed|adaptive", 0, "Sampling mode (default: fixed)", 0},
    {"daemon", 'd', 0, 0, "Run the program in daemon mode", 0},
    {0}
};

static error_t parse_opt(int key, char *arg, struct argp_state *state){
    struct arguments *arguments = state->input;

    switch(key){
        case 'd':
            arguments->daemon = 1;
            break;
        case 'm':
            if (strcmp(arg, "fixed") == 0){
                arguments->mode = MODE_FIXED;
            } else if (strcmp(arg, "adaptive") == 0){
                arguments->mode = MODE_ADAPTIVE;
            } else {
                argp_error(state, "mode must be fixed or adaptive");
            }
            break;
        default:
            return ARGP_ERR_UNKNOWN;
    }
    return 0;
}

static struct argp argp = {
    .options = options,
    .parser = parse_opt,
    .doc = doc
};

int config_parse(int argc, char **argv, struct arguments *arguments){
    arguments->mode = MODE_FIXED;
    arguments->daemon = 0;
    return argp_parse(&argp, argc, argv, 0, 0, arguments);
}
