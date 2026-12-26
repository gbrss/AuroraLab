#!/bin/sh
# Compila el motor a WebAssembly con Zig (pip install ziglang).
cd "$(dirname "$0")/.." || exit 1
python3 -m ziglang c++ -target wasm32-wasi -mexec-model=reactor -std=c++17 -O3 -flto -fno-exceptions -fno-rtti -s \
  -include web/hilos.h -Iinclude -Isrc web/web.cpp src/Engine.cpp src/Habla.cpp src/Gestos.cpp -o "${1:-web/motor.wasm}"
