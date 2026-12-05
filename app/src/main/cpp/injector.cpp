#include <android/log.h>
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/mman.h>
#include <sys/ptrace.h>
#include <sys/uio.h>
#include <sys/user.h>
#include <sys/wait.h>
#include <unistd.h>

#define TAG "LeonTapInject"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static uintptr_t find_module_base(pid_t pid, const char* mod_name) {
    char maps_path[64];
    snprintf(maps_path, sizeof(maps_path), "/proc/%d/maps", pid);
    FILE* fp = fopen(maps_path, "r");
    if (!fp) return 0;

    char line[512];
    uintptr_t base = 0;
    while (fgets(line, sizeof(line), fp)) {
        if (strstr(line, mod_name)) {
            char* dash = strchr(line, '-');
            if (dash) {
                *dash = '\0';
                base = strtoull(line, nullptr, 16);
                break;
            }
        }
    }
    fclose(fp);
    return base;
}

static uintptr_t get_remote_addr(pid_t pid, const char* local_lib, uintptr_t remote_base, void* local_sym) {
    uintptr_t local_base = find_module_base(getpid(), local_lib);
    if (!local_base || !remote_base || !local_sym) return 0;
    uintptr_t offset = reinterpret_cast<uintptr_t>(local_sym) - local_base;
    return remote_base + offset;
}

static int read_mem(pid_t pid, uintptr_t addr, void* buf, size_t len) {
    struct iovec local{buf, len};
    struct iovec remote{reinterpret_cast<void*>(addr), len};
    return process_vm_readv(pid, &local, 1, &remote, 1, 0) == static_cast<ssize_t>(len) ? 0 : -1;
}

static int write_mem(pid_t pid, uintptr_t addr, const void* buf, size_t len) {
    struct iovec local{const_cast<void*>(buf), len};
    struct iovec remote{reinterpret_cast<void*>(addr), len};
    return process_vm_writev(pid, &local, 1, &remote, 1, 0) == static_cast<ssize_t>(len) ? 0 : -1;
}

static int wait_stop(pid_t pid) {
    int status = 0;
    if (waitpid(pid, &status, 0) < 0) return -1;
    return WIFSTOPPED(status) ? 0 : -1;
}

int inject_library(pid_t pid, const char* so_path) {
    if (find_module_base(pid, so_path) != 0 || find_module_base(pid, "libleontap.so") != 0) {
        LOGI("libleontap.so уже загружена в PID %d", pid);
        return 0;
    }

    if (ptrace(PTRACE_ATTACH, pid, nullptr, nullptr) < 0) {
        LOGE("PTRACE_ATTACH failed for %d: %s", pid, strerror(errno));
        return -1;
    }
    if (wait_stop(pid) < 0) {
        LOGE("wait_stop after attach failed");
        ptrace(PTRACE_DETACH, pid, nullptr, nullptr);
        return -1;
    }

    struct user_pt_regs regs{}, orig_regs{};
    struct iovec io{};
    io.iov_base = &regs;
    io.iov_len = sizeof(regs);
    if (ptrace(PTRACE_GETREGSET, pid, NT_PRSTATUS, &io) < 0) {
        LOGE("PTRACE_GETREGSET failed: %s", strerror(errno));
        ptrace(PTRACE_DETACH, pid, nullptr, nullptr);
        return -1;
    }
    memcpy(&orig_regs, &regs, sizeof(regs));

    uintptr_t remote_dl_base = find_module_base(pid, "libdl.so");
    if (!remote_dl_base) remote_dl_base = find_module_base(pid, "linker64");

    uintptr_t remote_mmap = get_remote_addr(pid, "libc.so", find_module_base(pid, "libc.so"), reinterpret_cast<void*>(mmap));
    uintptr_t remote_dlopen = get_remote_addr(pid, "libdl.so", remote_dl_base, reinterpret_cast<void*>(dlopen));
    if (!remote_dlopen) {
        remote_dlopen = get_remote_addr(pid, "linker64", remote_dl_base, reinterpret_cast<void*>(dlopen));
    }

    if (!remote_mmap || !remote_dlopen) {
        LOGE("Не удалось найти адреса mmap/dlopen в процессе %d", pid);
        ptrace(PTRACE_SETREGSET, pid, NT_PRSTATUS, &io);
        ptrace(PTRACE_DETACH, pid, nullptr, nullptr);
        return -1;
    }

    // Шаг 1: вызываем mmap(NULL, 4096, PROT_READ|PROT_WRITE, MAP_PRIVATE|MAP_ANONYMOUS, -1, 0)
    // arm64: x0..x5 = args, x8 = syscall/pc, lr(x30) = 0 (вызовет SIGSEGV при возврате)
    regs = orig_regs;
    regs.regs[0] = 0;
    regs.regs[1] = 4096;
    regs.regs[2] = PROT_READ | PROT_WRITE;
    regs.regs[3] = MAP_PRIVATE | MAP_ANONYMOUS;
    regs.regs[4] = static_cast<uint64_t>(-1);
    regs.regs[5] = 0;
    regs.regs[30] = 0;
    regs.pc = remote_mmap;

    ptrace(PTRACE_SETREGSET, pid, NT_PRSTATUS, &io);
    ptrace(PTRACE_CONT, pid, nullptr, nullptr);
    waitpid(pid, nullptr, 0);

    ptrace(PTRACE_GETREGSET, pid, NT_PRSTATUS, &io);
    uintptr_t remote_buf = static_cast<uintptr_t>(regs.regs[0]);
    if (!remote_buf || remote_buf == static_cast<uintptr_t>(-1)) {
        LOGE("Remote mmap failed");
        ptrace(PTRACE_SETREGSET, pid, NT_PRSTATUS, &io);
        ptrace(PTRACE_DETACH, pid, nullptr, nullptr);
        return -1;
    }

    // Записываем путь к .so в выделенную память процесса
    size_t path_len = strlen(so_path) + 1;
    if (write_mem(pid, remote_buf, so_path, path_len) < 0) {
        LOGE("write_mem failed: %s", strerror(errno));
    }

    // Шаг 2: вызываем dlopen(remote_buf, RTLD_NOW)
    regs = orig_regs;
    regs.regs[0] = remote_buf;
    regs.regs[1] = RTLD_NOW;
    regs.regs[30] = 0;
    regs.pc = remote_dlopen;

    ptrace(PTRACE_SETREGSET, pid, NT_PRSTATUS, &io);
    ptrace(PTRACE_CONT, pid, nullptr, nullptr);
    waitpid(pid, nullptr, 0);

    ptrace(PTRACE_GETREGSET, pid, NT_PRSTATUS, &io);
    uintptr_t handle = static_cast<uintptr_t>(regs.regs[0]);
    LOGI("Remote dlopen handle для %s: 0x%llx", so_path, static_cast<unsigned long long>(handle));

    // Восстанавливаем исходные регистры и отсоединяемся
    memcpy(&regs, &orig_regs, sizeof(regs));
    ptrace(PTRACE_SETREGSET, pid, NT_PRSTATUS, &io);
    ptrace(PTRACE_DETACH, pid, nullptr, nullptr);

    return handle != 0 ? 0 : -1;
}

int main(int argc, char** argv) {
    if (argc < 3) {
        LOGE("Usage: leontap_inject <pid> <so_path>");
        return 1;
    }
    pid_t pid = static_cast<pid_t>(atoi(argv[1]));
    const char* so_path = argv[2];
    if (pid <= 0) {
        LOGE("Invalid PID: %s", argv[1]);
        return 1;
    }
    int res = inject_library(pid, so_path);
    return res == 0 ? 0 : 2;
}
