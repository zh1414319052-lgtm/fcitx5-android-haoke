// SPDX-License-Identifier: GPL-3.0-only
// The pinned librime prebuilt estimates a table as 4096 + 32 * syllables + 64 * entries.
// A tiny dictionary can need more just for its marisa trie. Growing the mapping during
// Table::Build invalidates its live metadata/index pointers, even on a successful remap.
// Reserve headroom before allocating, then reject any unexpected in-place expansion.
// ShrinkToFit still writes the actual size. No dictionary content is altered.
#include <cstddef>
#include <limits>

#if __SIZEOF_SIZE_T__ == 8
#define SIZE_CODE "m"
#else
#define SIZE_CODE "j"
#endif

extern "C" {
bool createOriginal(void*, size_t) asm("__real__ZN4rime10MappedFile6CreateE" SIZE_CODE);
bool createWithRoom(void*, size_t) asm("__wrap__ZN4rime10MappedFile6CreateE" SIZE_CODE);
bool resizeOriginal(void*, size_t) asm("__real__ZN4rime10MappedFile6ResizeE" SIZE_CODE);
bool resizeSafely(void*, size_t) asm("__wrap__ZN4rime10MappedFile6ResizeE" SIZE_CODE);
bool isOpen(const void*) asm("_ZNK4rime10MappedFile6IsOpenEv");
size_t capacity(const void*) asm("_ZNK4rime10MappedFile8capacityEv");

bool createWithRoom(void* file, size_t estimate) {
    constexpr size_t headroom = 64 * 1024;
    if (estimate > std::numeric_limits<size_t>::max() - headroom) return false;
    return createOriginal(file, estimate + headroom);
}

bool resizeSafely(void* file, size_t size) {
    if (isOpen(file) && size > capacity(file)) return false;
    return resizeOriginal(file, size);
}
}
