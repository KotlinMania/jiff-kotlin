#ifndef JIFF_TZ_SYSTEM_ANDROID_TZ_SYSTEM_ANDROID_WRAPPER_H
#define JIFF_TZ_SYSTEM_ANDROID_TZ_SYSTEM_ANDROID_WRAPPER_H

#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

void* jiffTzSystemAndroidDlopen(const char* filename, int32_t flag);
int32_t jiffTzSystemAndroidDlclose(void* handle);
char* jiffTzSystemAndroidDlerror(void);
void* jiffTzSystemAndroidDlsym(void* handle, const char* symbol);

#ifdef __cplusplus
}
#endif

#endif /* JIFF_TZ_SYSTEM_ANDROID_TZ_SYSTEM_ANDROID_WRAPPER_H */
