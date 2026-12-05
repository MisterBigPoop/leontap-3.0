#include <android/log.h>
#include <fcntl.h>
#include <pthread.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define TAG "LeonTapNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static const char* kEspDatPath = "/data/local/tmp/leontap_esp.dat";

#pragma pack(push, 1)
struct LeonTapEspHeader {
    char magic[4];      // "LTES"
    uint32_t version;   // 1
    uint32_t pid;       // PID текущего процесса
    uint32_t tick;      // счётчик обновлений
};
#pragma pack(pop)

static uintptr_t find_lib_base(const char* name) {
    FILE* fp = fopen("/proc/self/maps", "r");
    if (!fp) return 0;

    char line[512];
    uintptr_t base = 0;
    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, name)) {
            char* dash = strchr(line, '-');
            if (dash) {
                *dash = '\0';
                base = static_cast<uintptr_t>(strtoull(line, nullptr, 16));
                break;
            }
        }
    }
    fclose(fp);
    return base;
}

static void write_esp_snapshot(uint32_t tick) {
    int fd = open(kEspDatPath, O_WRONLY | O_CREAT | O_TRUNC, 0666);
    if (fd < 0) {
        LOGE("Не удалось открыть %s", kEspDatPath);
        return;
    }

    LeonTapEspHeader hdr{};
    memcpy(hdr.magic, "LTES", 4);
    hdr.version = 1;
    hdr.pid = static_cast<uint32_t>(getpid());
    hdr.tick = tick;

    uintptr_t il2cpp_base = find_lib_base("libil2cpp.so");

    write(fd, &hdr, sizeof(hdr));
    write(fd, &il2cpp_base, sizeof(il2cpp_base));
    close(fd);
}

static void* esp_worker_thread(void*) {
    LOGI("Поток LeonTapNative запущен, PID=%d", getpid());
    uint32_t tick = 1;
    while (true) {
        write_esp_snapshot(tick++);
        sleep(1);
    }
    return nullptr;
}

__attribute__((constructor))
void on_library_loaded() {
    LOGI("libleontap.so загружена в процесс PID=%d", getpid());
    write_esp_snapshot(0);

    pthread_t tid;
    if (pthread_create(&tid, nullptr, esp_worker_thread, nullptr) == 0) {
        pthread_detach(tid);
    }
}
