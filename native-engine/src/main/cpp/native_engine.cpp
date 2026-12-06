#include "native_engine.h"

#include <android/log.h>
#include <dirent.h>
#include <sys/stat.h>
#include <unistd.h>

#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <sstream>
#include <vector>

#define LOG_TAG "BlackBoxNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

namespace blackbox {

std::string DetectCompileAbi() {
#if defined(__aarch64__)
    return "arm64-v8a";
#elif defined(__arm__)
    return "armeabi-v7a";
#elif defined(__x86_64__)
    return "x86_64";
#elif defined(__i386__)
    return "x86";
#else
    return "unknown";
#endif
}

int64_t ComputeDirectorySizeBytes(const std::string& path) {
    struct stat st{};
    if (lstat(path.c_str(), &st) != 0) {
        return 0;
    }
    if (S_ISREG(st.st_mode)) {
        return static_cast<int64_t>(st.st_size);
    }
    if (!S_ISDIR(st.st_mode)) {
        return 0;
    }

    DIR* dir = opendir(path.c_str());
    if (!dir) {
        return 0;
    }

    int64_t total = 0;
    struct dirent* entry = nullptr;
    while ((entry = readdir(dir)) != nullptr) {
        if (std::strcmp(entry->d_name, ".") == 0 || std::strcmp(entry->d_name, "..") == 0) {
            continue;
        }
        std::string childPath = path + "/" + entry->d_name;
        struct stat childStat{};
        if (lstat(childPath.c_str(), &childStat) == 0) {
            if (S_ISREG(childStat.st_mode)) {
                total += static_cast<int64_t>(childStat.st_size);
            } else if (S_ISDIR(childStat.st_mode)) {
                total += ComputeDirectorySizeBytes(childPath);
            }
        }
    }
    closedir(dir);
    return total;
}

static std::string NormalizeLexicalPath(const std::string& input) {
    std::vector<std::string> parts;
    std::stringstream ss(input);
    std::string token;
    bool isAbsolute = !input.empty() && input[0] == '/';
    while (std::getline(ss, token, '/')) {
        if (token.empty() || token == ".") {
            continue;
        }
        if (token == "..") {
            if (!parts.empty() && parts.back() != "..") {
                parts.pop_back();
            } else if (!isAbsolute) {
                parts.push_back("..");
            }
        } else {
            parts.push_back(token);
        }
    }
    std::string result = isAbsolute ? "/" : "";
    for (size_t i = 0; i < parts.size(); ++i) {
        if (i > 0) result += "/";
        result += parts[i];
    }
    return result.empty() ? (isAbsolute ? "/" : ".") : result;
}

bool ValidateSandboxContainment(const std::string& rootPath, const std::string& candidatePath) {
    if (rootPath.empty() || candidatePath.empty()) {
        return false;
    }
    std::string normRoot = NormalizeLexicalPath(rootPath);
    std::string normCandidate = NormalizeLexicalPath(candidatePath);
    if (normCandidate == normRoot) {
        return true;
    }
    std::string rootWithSlash = (normRoot.back() == '/') ? normRoot : (normRoot + "/");
    return normCandidate.rfind(rootWithSlash, 0) == 0;
}

ElfInspectionResult InspectElfHeaderBytes(const uint8_t* data, size_t length) {
    ElfInspectionResult result{};
    if (!data || length < 20) {
        return result;
    }
    // Check ELF magic: 0x7F 'E' 'L' 'F'
    if (data[0] != 0x7F || data[1] != 'E' || data[2] != 'L' || data[3] != 'F') {
        return result;
    }
    result.validElf = true;
    uint8_t elfClass = data[4];
    result.bitness = (elfClass == 2) ? 64 : ((elfClass == 1) ? 32 : 0);
    // e_machine is little-endian uint16 at offset 18
    result.machine = static_cast<int>(data[18]) | (static_cast<int>(data[19]) << 8);
    return result;
}

uint32_t ComputeCrc32(const uint8_t* data, size_t length) {
    uint32_t crc = 0xFFFFFFFFu;
    for (size_t i = 0; i < length; ++i) {
        crc ^= data[i];
        for (int b = 0; b < 8; ++b) {
            uint32_t mask = -(crc & 1u);
            crc = (crc >> 1) ^ (0xEDB88320u & mask);
        }
    }
    return ~crc;
}

} // namespace blackbox

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    LOGI("BlackBox Next native engine initialized on ABI: %s", blackbox::DetectCompileAbi().c_str());
    return JNI_VERSION_1_6;
}

JNIEXPORT jstring JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeGetEngineInfo(JNIEnv* env, jclass /*clazz*/) {
    std::ostringstream out;
    out << "abi=" << blackbox::DetectCompileAbi()
        << ";ptr_bits=" << (sizeof(void*) * 8)
        << ";page_size=" << sysconf(_SC_PAGESIZE)
        << ";cpp=" << __cplusplus;
    return env->NewStringUTF(out.str().c_str());
}

JNIEXPORT jlong JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeCalculateDirectoryBytes(
    JNIEnv* env,
    jclass /*clazz*/,
    jstring jPath
) {
    if (!jPath) return 0L;
    const char* rawPath = env->GetStringUTFChars(jPath, nullptr);
    if (!rawPath) return 0L;
    std::string path(rawPath);
    env->ReleaseStringUTFChars(jPath, rawPath);
    return static_cast<jlong>(blackbox::ComputeDirectorySizeBytes(path));
}

JNIEXPORT jboolean JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeValidateSandboxPath(
    JNIEnv* env,
    jclass /*clazz*/,
    jstring jRootPath,
    jstring jCandidatePath
) {
    if (!jRootPath || !jCandidatePath) return JNI_FALSE;
    const char* rawRoot = env->GetStringUTFChars(jRootPath, nullptr);
    const char* rawCandidate = env->GetStringUTFChars(jCandidatePath, nullptr);
    bool valid = false;
    if (rawRoot && rawCandidate) {
        valid = blackbox::ValidateSandboxContainment(rawRoot, rawCandidate);
    }
    if (rawRoot) env->ReleaseStringUTFChars(jRootPath, rawRoot);
    if (rawCandidate) env->ReleaseStringUTFChars(jCandidatePath, rawCandidate);
    return valid ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jintArray JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeInspectElfHeader(
    JNIEnv* env,
    jclass /*clazz*/,
    jbyteArray jHeaderBytes
) {
    jint out[3] = {0, 0, 0};
    if (jHeaderBytes) {
        jsize len = env->GetArrayLength(jHeaderBytes);
        std::vector<uint8_t> buf(static_cast<size_t>(len));
        env->GetByteArrayRegion(jHeaderBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
        auto res = blackbox::InspectElfHeaderBytes(buf.data(), buf.size());
        out[0] = res.validElf ? 1 : 0;
        out[1] = res.bitness;
        out[2] = res.machine;
    }
    jintArray result = env->NewIntArray(3);
    if (result) {
        env->SetIntArrayRegion(result, 0, 3, out);
    }
    return result;
}

JNIEXPORT jlong JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeComputeCrc32(
    JNIEnv* env,
    jclass /*clazz*/,
    jbyteArray jBytes
) {
    if (!jBytes) return 0L;
    jsize len = env->GetArrayLength(jBytes);
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(jBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    uint32_t crc = blackbox::ComputeCrc32(buf.data(), buf.size());
    return static_cast<jlong>(crc);
}

JNIEXPORT jlongArray JNICALL
Java_com_blackbox_nativeengine_NativeBridge_nativeReadSelfMemoryPages(
    JNIEnv* env,
    jclass /*clazz*/
) {
    jlong out[2] = {0L, 0L};
    std::ifstream statm("/proc/self/statm");
    if (statm.is_open()) {
        long vmPages = 0;
        long rssPages = 0;
        statm >> vmPages >> rssPages;
        long pageSize = sysconf(_SC_PAGESIZE);
        if (pageSize <= 0) pageSize = 4096;
        out[0] = static_cast<jlong>(vmPages) * pageSize;
        out[1] = static_cast<jlong>(rssPages) * pageSize;
    }
    jlongArray result = env->NewLongArray(2);
    if (result) {
        env->SetLongArrayRegion(result, 0, 2, out);
    }
    return result;
}

} // extern "C"
