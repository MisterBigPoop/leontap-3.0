#include <android/log.h>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fcntl.h>
#include <pthread.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#include "offsets.h"
#include "esp_data.h"

#define LOG_TAG "LeonTapNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

struct Vector3 {
    float x, y, z;
};

// Сигнатуры Il2Cpp методов (arm64 AAPCS64)
using FnGetPlayerManager    = void* (*)();
using FnGetPlayerHP         = int (*)(void* playerController);
using FnGetMainCameraHolder = void* (*)();
using FnGetMainCameraComp   = void* (*)(void* playerMainCamera);
using FnWorldToScreenPoint  = Vector3 (*)(void* camera, Vector3 pos);
using FnTransformGetPos     = Vector3 (*)(void* transform);

template <typename T>
static inline T read_mem(uintptr_t addr) {
    if (addr < 0x10000) return T{};
    return *reinterpret_cast<T*>(addr);
}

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

static EspFramePacket* map_shared_packet() {
    int fd = open(ESP_SHARED_PATH, O_RDWR | O_CREAT, 0666);
    if (fd < 0) return nullptr;
    fchmod(fd, 0666);
    if (ftruncate(fd, sizeof(EspFramePacket)) != 0) {
        close(fd);
        return nullptr;
    }
    void* ptr = mmap(nullptr, sizeof(EspFramePacket), PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
    close(fd);
    if (ptr == MAP_FAILED) return nullptr;
    return reinterpret_cast<EspFramePacket*>(ptr);
}

static bool world_to_screen(FnWorldToScreenPoint fnW2S, void* camera, const Vector3& world,
                            float screenH, float& outX, float& outY) {
    if (!camera || !fnW2S) return false;
    Vector3 res = fnW2S(camera, world);
    if (res.z <= 0.01f) return false; // за спиной камеры
    outX = res.x;
    outY = screenH - res.y; // Unity Y снизу вверх -> Android Canvas Y сверху вниз
    return true;
}

static void* worker_thread(void* arg) {
    (void)arg;
    uintptr_t base = 0;
    while ((base = find_module_base(Offsets::Il2CppLibName)) == 0) {
        usleep(200000);
    }

    LOGI("libil2cpp.so base: 0x%lx", static_cast<unsigned long>(base));

    auto fnGetPlayerManager    = reinterpret_cast<FnGetPlayerManager>(base + Offsets::RVA_GetPlayerManager);
    auto fnGetPlayerHP         = reinterpret_cast<FnGetPlayerHP>(base + Offsets::RVA_GetPlayerHP);
    auto fnGetMainCameraHolder = reinterpret_cast<FnGetMainCameraHolder>(base + Offsets::RVA_GetMainCameraHolder);
    auto fnGetMainCameraComp   = reinterpret_cast<FnGetMainCameraComp>(base + Offsets::RVA_GetMainCameraComp);
    auto fnWorldToScreenPoint  = reinterpret_cast<FnWorldToScreenPoint>(base + Offsets::RVA_WorldToScreenPoint);
    auto fnTransformGetPos     = reinterpret_cast<FnTransformGetPos>(base + Offsets::RVA_TransformGetPos);

    EspFramePacket* shared = map_shared_packet();
    if (!shared) {
        LOGI("Failed to map shared ESP packet");
        return nullptr;
    }

    uint32_t seq = 0;

    while (true) {
        usleep(16000); // ~60 FPS

        void* playerMgr = fnGetPlayerManager();
        void* camHolder = fnGetMainCameraHolder();
        if (!playerMgr || !camHolder) {
            shared->count = 0;
            continue;
        }

        void* camera = fnGetMainCameraComp(camHolder);
        if (!camera) {
            camera = reinterpret_cast<void*>(
                read_mem<uintptr_t>(reinterpret_cast<uintptr_t>(camHolder) + Offsets::PlayerMainCamera::Camera)
            );
        }
        if (!camera) {
            shared->count = 0;
            continue;
        }

        // Чтение Dictionary<int, PlayerController> по оффсету 0x20
        uintptr_t dictPtr = read_mem<uintptr_t>(reinterpret_cast<uintptr_t>(playerMgr) + Offsets::PlayerManager::PlayersDict);
        if (dictPtr < 0x10000) {
            shared->count = 0;
            continue;
        }

        // Стандартная структура Il2Cpp Dictionary:
        // entries array = +0x18, count = +0x20; entry size = 24 bytes (hashCode:4, next:4, key:4, pad:4, value:8)
        uintptr_t entries = read_mem<uintptr_t>(dictPtr + 0x18);
        int32_t dictCount = read_mem<int32_t>(dictPtr + 0x20);
        if (entries < 0x10000 || dictCount <= 0 || dictCount > 64) {
            shared->count = 0;
            continue;
        }

        // Первый проход: ищем локального игрока и его команду
        uint8_t localTeam = 0;
        for (int i = 0; i < dictCount; ++i) {
            uintptr_t entryBase = entries + 0x20 + static_cast<uintptr_t>(i) * 24;
            int32_t hashCode = read_mem<int32_t>(entryBase + 0x0);
            if (hashCode < 0) continue;

            uintptr_t pc = read_mem<uintptr_t>(entryBase + 0x10);
            if (pc < 0x10000) continue;

            uintptr_t photonPlayer = read_mem<uintptr_t>(pc + Offsets::PlayerController::PhotonPlayer);
            if (photonPlayer < 0x10000) continue;

            bool isLocal = read_mem<bool>(photonPlayer + Offsets::PhotonPlayer::IsLocal);
            if (isLocal) {
                localTeam = read_mem<uint8_t>(pc + Offsets::PlayerController::Team);
                break;
            }
        }

        // Второй проход: собираем врагов
        EspFramePacket localFrame{};
        localFrame.magic = ESP_MAGIC;
        localFrame.seq = ++seq;
        localFrame.screenW = shared->screenW > 0 ? shared->screenW : 2400;
        localFrame.screenH = shared->screenH > 0 ? shared->screenH : 1080;

        int outIdx = 0;
        float scrH = static_cast<float>(localFrame.screenH);

        for (int i = 0; i < dictCount && outIdx < MAX_ESP_PLAYERS; ++i) {
            uintptr_t entryBase = entries + 0x20 + static_cast<uintptr_t>(i) * 24;
            int32_t hashCode = read_mem<int32_t>(entryBase + 0x0);
            if (hashCode < 0) continue;

            uintptr_t pc = read_mem<uintptr_t>(entryBase + 0x10);
            if (pc < 0x10000) continue;

            uintptr_t photonPlayer = read_mem<uintptr_t>(pc + Offsets::PlayerController::PhotonPlayer);
            if (photonPlayer < 0x10000) continue;

            bool isLocal = read_mem<bool>(photonPlayer + Offsets::PhotonPlayer::IsLocal);
            if (isLocal) continue;

            uint8_t team = read_mem<uint8_t>(pc + Offsets::PlayerController::Team);
            if (team == 0 || team == 3) continue; // None или Spectator
            if (localTeam != 0 && team == localTeam) continue; // союзник

            int hp = fnGetPlayerHP(reinterpret_cast<void*>(pc));
            if (hp <= 0) continue;

            uintptr_t rootTransform = read_mem<uintptr_t>(pc + Offsets::PlayerController::Transform);
            if (rootTransform < 0x10000) continue;

            Vector3 feetWorld = fnTransformGetPos(reinterpret_cast<void*>(rootTransform));
            Vector3 headWorld = { feetWorld.x, feetWorld.y + 1.75f, feetWorld.z };

            uintptr_t biped = read_mem<uintptr_t>(pc + Offsets::PlayerController::CharacterBiped);
            uintptr_t headTf = 0, neckTf = 0, spineTf = 0, lHandTf = 0, rHandTf = 0;
            if (biped >= 0x10000) {
                headTf  = read_mem<uintptr_t>(biped + Offsets::BipedMap::Head);
                neckTf  = read_mem<uintptr_t>(biped + Offsets::BipedMap::Neck);
                spineTf = read_mem<uintptr_t>(biped + Offsets::BipedMap::Spine2);
                lHandTf = read_mem<uintptr_t>(biped + Offsets::BipedMap::LeftHand);
                rHandTf = read_mem<uintptr_t>(biped + Offsets::BipedMap::RightHand);

                if (headTf >= 0x10000) {
                    headWorld = fnTransformGetPos(reinterpret_cast<void*>(headTf));
                    headWorld.y += 0.18f;
                }
            }

            EspPlayerData item{};
            if (!world_to_screen(fnWorldToScreenPoint, camera, feetWorld, scrH, item.feetX, item.feetY)) continue;
            if (!world_to_screen(fnWorldToScreenPoint, camera, headWorld, scrH, item.headX, item.headY)) continue;

            item.valid = 1;
            item.hp = hp;
            item.team = team;

            if (neckTf >= 0x10000) {
                Vector3 p = fnTransformGetPos(reinterpret_cast<void*>(neckTf));
                world_to_screen(fnWorldToScreenPoint, camera, p, scrH, item.neckX, item.neckY);
            }
            if (spineTf >= 0x10000) {
                Vector3 p = fnTransformGetPos(reinterpret_cast<void*>(spineTf));
                world_to_screen(fnWorldToScreenPoint, camera, p, scrH, item.spineX, item.spineY);
            }
            if (lHandTf >= 0x10000) {
                Vector3 p = fnTransformGetPos(reinterpret_cast<void*>(lHandTf));
                world_to_screen(fnWorldToScreenPoint, camera, p, scrH, item.lHandX, item.lHandY);
            }
            if (rHandTf >= 0x10000) {
                Vector3 p = fnTransformGetPos(reinterpret_cast<void*>(rHandTf));
                world_to_screen(fnWorldToScreenPoint, camera, p, scrH, item.rHandX, item.rHandY);
            }

            localFrame.players[outIdx++] = item;
        }

        localFrame.count = outIdx;
        memcpy(shared, &localFrame, sizeof(EspFramePacket));
    }

    return nullptr;
}

__attribute__((constructor))
static void on_library_load() {
    pthread_t tid;
    pthread_create(&tid, nullptr, worker_thread, nullptr);
    pthread_detach(tid);
}
