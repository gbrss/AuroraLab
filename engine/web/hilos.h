// WebAssembly corre en un solo hilo: libc++ no trae std::mutex y aquí no hace falta.
#pragma once
#include <version>
#if defined(__wasm__) && !defined(__wasm_atomics__)
namespace std {
struct mutex { void lock() {} void unlock() {} bool try_lock() { return true; } };
}
#endif
