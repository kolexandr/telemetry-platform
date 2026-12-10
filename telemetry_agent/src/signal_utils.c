#include <signal.h>
#include <string.h>

#include "log_utils.h"
#include "signal_utils.h"

static volatile sig_atomic_t interrupted = 0;

static void signal_handler(int signal_number){
    (void)signal_number;
    interrupted = 1;
}

int configure_signals(){
    struct sigaction action;
    memset(&action, 0, sizeof(action));
    sigemptyset(&action.sa_mask);
    action.sa_handler = signal_handler;

    const int signals[] = {SIGINT, SIGQUIT, SIGTERM};
    for (size_t i = 0; i < sizeof(signals) / sizeof(signals[0]); i++){
        if (sigaction(signals[i], &action, NULL) == -1){
            log_error("Failed to configure signals");
            return 1;
        }
    }
    signal(SIGPIPE, SIG_IGN);
    return 0;
}

int is_interrupted(){
    return interrupted ? 1 : 0;
}
