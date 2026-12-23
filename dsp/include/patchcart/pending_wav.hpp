#pragma once
#include <cerrno>
#include <cstdio>
#include <string>
#include <sys/stat.h>
#ifndef _WIN32
#include <fcntl.h>
#include <unistd.h>
#endif

namespace patchcart {
// Reserve the staging name exclusively. A crash can leave a .part file but
// never truncates a take or exposes a partial body to the library.
class PendingWav {
    std::string path_, staging_;
    FILE* file_ = nullptr;

    static FILE* create(const char* path) {
#ifdef _WIN32
        return std::fopen(path, "wbx");
#else
        const int fd = ::open(path, O_WRONLY | O_CREAT | O_EXCL | O_CLOEXEC, 0600);
        if (fd < 0)
            return nullptr;
        FILE* f = ::fdopen(fd, "wb");
        if (!f) {
            const int err = errno;
            ::close(fd);
            std::remove(path);
            errno = err;
        }
        return f;
#endif
    }

  public:
    PendingWav() = default;
    PendingWav(const PendingWav&) = delete;
    PendingWav& operator=(const PendingWav&) = delete;
    ~PendingWav() {
        if (file_)
            finish(false);
    }

    FILE* open(const std::string& path) {
        struct stat st {};
        if (::stat(path.c_str(), &st) == 0) {
            errno = EEXIST;
            return nullptr;
        }
        if (errno != ENOENT)
            return nullptr;
        path_ = path;
        staging_ = path + ".part";
        return file_ = create(staging_.c_str());
    }
    bool finish(bool ok) {
        if (!file_)
            return false;
        if (std::fclose(file_) != 0)
            ok = false;
        file_ = nullptr;
#ifdef _WIN32
        if (ok && std::rename(staging_.c_str(), path_.c_str()) == 0)
            return true;
#else
        // Android's emulated storage does not always support hard links.
        // Reserve the final path before replacing our own empty placeholder.
        if (ok) {
            if (auto* reservation = create(path_.c_str())) {
                if (!std::fclose(reservation) && !std::rename(staging_.c_str(), path_.c_str()))
                    return true;
                std::remove(path_.c_str());
            }
        }
#endif
        std::remove(staging_.c_str());
        return false;
    }
};
} // namespace patchcart
