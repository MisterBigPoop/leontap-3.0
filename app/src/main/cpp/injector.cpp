#include <android/log.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <pthread.h>
#include <unistd.h>
#include "offsets.h"

#define LOG_TAG "LeonTapNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

static uintptr_t find_module_base(const char* lib_name) {
    FILE* fp = fopen("/proc/self/maps", "r");
    if (!fp) return 0;

    char line[512];
    uintptr_t base = 0;

    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, lib_name)) {
            unsigned long start = 0;
            if (sscanf(line, "%lx-", &start) == 1) {
                base = static_cast<uintptr_t>(start);
                break;
            }
        }
    }

    fclose(fp);
    return base;
}

static void* worker_thread(void* arg) {
    (void)arg;
    uintptr_t il2cpp_base = 0;

    while ((il2cpp_base = find_module_base(Offsets::Il2CppLibName)) == 0) {
        usleep(200000);
    }

    LOGI("libil2cpp.so base: 0x%lx", static_cast<unsigned long>(il2cpp_base));
    LOGI("PlayerManager RVA addr: 0x%lx", static_cast<unsigned long>(il2cpp_base + Offsets::RVA_GetPlayerManager));
    LOGI("GetPlayerHP RVA addr: 0x%lx", static_cast<unsigned long>(il2cpp_base + Offsets::RVA_GetPlayerHP));
    LOGI("WorldToScreen RVA addr: 0x%lx", static_cast<unsigned long>(il2cpp_base + Offsets::RVA_WorldToScreenPoint));

    // Здесь дальше подключается цикл чтения игроков/ESP и отрисовка меню (ImGui / overlay)
    while (true) {
        sleep(2);
    }
    return nullptr;
}

__attribute__((constructor))
static void on_library_load() {
    pthread_t tid;
    pthread_create(&tid, nullptr, worker_thread, nullptr);
    pthread_detach(tid);
}
