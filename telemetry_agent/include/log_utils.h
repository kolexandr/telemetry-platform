#ifndef LOG_UTILS_H
#define LOG_UTILS_H

void log_open(void);

void log_set_level(int level);

void log_close(void);

void log_error(const char *format, ...) __attribute__((format(printf, 1, 2)));

void log_warn(const char *format, ...) __attribute__((format(printf, 1, 2)));

void log_info(const char *format, ...) __attribute__((format(printf, 1, 2)));

void log_debug(const char *format, ...) __attribute__((format(printf, 1, 2)));

#endif
