#ifndef BLACKBOX_NEXT_NATIVE_ENGINE_H
#define BLACKBOX_NEXT_NATIVE_ENGINE_H

#include <jni.h>
#include <cstdint>
#include <string>

namespace blackbox {

struct ElfInspectionResult {
    bool validElf = false;
    int bitness = 0;       // 32 or 64
    int machine = 0;       // EM_ARM=40, EM_AARCH64=183, EM_386=3, EM_X86_64=62
};

std::string DetectCompileAbi();
int64_t ComputeDirectorySizeBytes(const std::string& path);
bool ValidateSandboxContainment(const std::string& rootPath, const std::string& candidatePath);
ElfInspectionResult InspectElfHeaderBytes(const uint8_t* data, size_t length);
uint32_t ComputeCrc32(const uint8_t* data, size_t length);

} // namespace blackbox

#endif // BLACKBOX_NEXT_NATIVE_ENGINE_H
