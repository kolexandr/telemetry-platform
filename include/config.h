#ifndef CONFIG_H
#define CONFIG_H

enum sampling_mode {
    MODE_FIXED,
    MODE_ADAPTIVE
};

struct arguments {
    enum sampling_mode mode;
    int daemon;
};

int config_parse(int argc, char **argv, struct arguments *arguments);

#endif
