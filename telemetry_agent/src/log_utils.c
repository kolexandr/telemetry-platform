#include <stdarg.h>
#include <syslog.h>
#include <unistd.h>

#include "log_utils.h"

void log_open(void){
    int options = LOG_PID | LOG_NDELAY;
    // A service's stderr is never a terminal, so this only echoes logs during manual runs.
    if (isatty(STDERR_FILENO)){
        options |= LOG_PERROR;
    }
    openlog("telemetry-agent", options, LOG_DAEMON);
    setlogmask(LOG_UPTO(LOG_INFO));
}

void log_set_level(int level){
    setlogmask(LOG_UPTO(level));
}

void log_close(void){
    closelog();
}

#define DEFINE_LOG(name, priority)                 \
    void name(const char *format, ...){            \
        va_list args;                              \
        va_start(args, format);                    \
        vsyslog(priority, format, args);           \
        va_end(args);                              \
    }

DEFINE_LOG(log_error, LOG_ERR)
DEFINE_LOG(log_warn, LOG_WARNING)
DEFINE_LOG(log_info, LOG_INFO)
DEFINE_LOG(log_debug, LOG_DEBUG)
