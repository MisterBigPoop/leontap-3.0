#pragma once
#include <cstdint>

constexpr const char* ESP_SHARED_PATH = "/data/local/tmp/leontap_esp.dat";
constexpr uint32_t ESP_MAGIC = 0x4C544553; // "LTES"
constexpr int MAX_ESP_PLAYERS = 32;

#pragma pack(push, 1)
struct EspPlayerData {
    int32_t valid;
    int32_t hp;
    int32_t team;          // 1 = Tr, 2 = Ct
    float headX, headY;    // экранные координаты головы (верх бокса)
    float feetX, feetY;    // экранные координаты ног (низ бокса)
    float neckX, neckY;
    float spineX, spineY;
    float lHandX, lHandY;
    float rHandX, rHandY;
};

struct EspFramePacket {
    uint32_t magic;
    uint32_t seq;
    int32_t screenW;
    int32_t screenH;
    int32_t count;
    EspPlayerData players[MAX_ESP_PLAYERS];
};
#pragma pack(pop)
