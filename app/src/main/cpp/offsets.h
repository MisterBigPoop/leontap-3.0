#pragma once
#include <cstdint>

namespace Offsets {
    constexpr const char* TargetPackage = "com.b3bl1.standfade";
    constexpr const char* Il2CppLibName = "libil2cpp.so";

    // RVA (от базы libil2cpp.so)
    constexpr uintptr_t RVA_GetPlayerManager       = 0x1A40224;
    constexpr uintptr_t RVA_GetPlayerById          = 0x17E09F8;
    constexpr uintptr_t RVA_GetPlayerHashSet       = 0x17E11AC;

    constexpr uintptr_t RVA_GetPlayerHP            = 0x17DDF04;
    constexpr uintptr_t RVA_ReadHPFromPhoton       = 0x14DA2F8;
    constexpr uintptr_t RVA_WriteHPToPhoton        = 0x14D9F44;

    constexpr uintptr_t RVA_PhotonPlayer_GetID     = 0x18C3598;
    constexpr uintptr_t RVA_PhotonPlayer_GetNick   = 0x18C35A0;

    constexpr uintptr_t RVA_GetMainCameraHolder    = 0x17DFC14;
    constexpr uintptr_t RVA_GetMainCameraComp      = 0x17DF904;
    constexpr uintptr_t RVA_WorldToScreenPoint     = 0x232304C;
    constexpr uintptr_t RVA_TransformGetPos        = 0x283FFC0;
    constexpr uintptr_t RVA_TransformGetLocalToWld = 0x2840F48;

    constexpr uintptr_t RVA_HitboxGetPos           = 0x17D17A4;
    constexpr uintptr_t RVA_HitboxGetBoneType      = 0x17D1740;
    constexpr uintptr_t RVA_HitboxGetCollider      = 0x17D178C;

    namespace PlayerManager {
        constexpr uintptr_t PlayersDict            = 0x20;
        constexpr uintptr_t PlayersHashSet         = 0x28;
        constexpr uintptr_t PlayerRef_0x68         = 0x68;
        constexpr uintptr_t PlayerRef_0x70         = 0x70;
    }

    namespace PlayerController {
        constexpr uintptr_t MainCameraHolder       = 0x20;
        constexpr uintptr_t FpsCameraHolder        = 0x28;
        constexpr uintptr_t CharacterBiped         = 0x30;
        constexpr uintptr_t ArmsBiped              = 0x38;
        constexpr uintptr_t Team                   = 0x49;
        constexpr uintptr_t MovementController     = 0x68;
        constexpr uintptr_t PlayerHitController    = 0x78;
        constexpr uintptr_t NetworkController      = 0x88;
        constexpr uintptr_t PlayerMainCamera       = 0xB0;
        constexpr uintptr_t Transform              = 0xC8;
        constexpr uintptr_t CharacterController    = 0xE0;
        constexpr uintptr_t PhotonView             = 0x110;
        constexpr uintptr_t PhotonPlayer           = 0x120;
    }

    namespace PhotonPlayer {
        constexpr uintptr_t ActorID                = 0x10;
        constexpr uintptr_t NameField              = 0x18;
        constexpr uintptr_t UserId                 = 0x20;
        constexpr uintptr_t IsLocal                = 0x28;
        constexpr uintptr_t IsInactive             = 0x29;
    }

    namespace PlayerMainCamera {
        constexpr uintptr_t Camera                 = 0x18;
        constexpr uintptr_t ScopeZoomer            = 0x20;
        constexpr uintptr_t AnimController         = 0x28;
        constexpr uintptr_t Transform              = 0x30;
        constexpr uintptr_t MainCamera             = 0x38;
        constexpr uintptr_t PlayerCtrl             = 0x40;
    }

    namespace BipedMap {
        constexpr uintptr_t Head                   = 0x18;
        constexpr uintptr_t Neck                   = 0x20;
        constexpr uintptr_t Spine1                 = 0x28;
        constexpr uintptr_t Spine2                 = 0x30;
        constexpr uintptr_t LeftShoulder           = 0x38;
        constexpr uintptr_t LeftUpperarm           = 0x40;
        constexpr uintptr_t LeftForearm            = 0x48;
        constexpr uintptr_t LeftHand               = 0x50;
        constexpr uintptr_t RightShoulder          = 0x58;
        constexpr uintptr_t RightUpperarm          = 0x60;
        constexpr uintptr_t RightForearm           = 0x68;
        constexpr uintptr_t RightHand              = 0x70;
        constexpr uintptr_t Hip                    = 0x78;
    }

    namespace HitController {
        constexpr uintptr_t HitboxesDict           = 0x58;
    }
}
