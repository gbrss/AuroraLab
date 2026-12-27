# Para escribir Ogg Vorbis: libogg y libvorbis, de Xiph.Org, con licencia BSD.
include(FetchContent)
FetchContent_Declare(ogg URL https://github.com/xiph/ogg/archive/refs/tags/v1.3.5.tar.gz
  URL_HASH SHA256=f6f1b04cfa4e98b70ffe775d5e302d9c6b98541f05159af6de2d6617817ed7d6 SOURCE_SUBDIR no_compilar)
FetchContent_Declare(vorbis URL https://github.com/xiph/vorbis/archive/refs/tags/v1.3.7.tar.gz
  URL_HASH SHA256=270c76933d0934e42c5ee0a54a36280e2d87af1de3cc3e584806357e237afd13 SOURCE_SUBDIR no_compilar)
FetchContent_MakeAvailable(ogg vorbis)
# Se compilan solo los archivos que hacen falta. libogg espera este, que arma su propio instalador.
file(WRITE ${CMAKE_CURRENT_BINARY_DIR}/ogg_tipos/ogg/config_types.h "#include <stdint.h>
typedef int16_t ogg_int16_t; typedef uint16_t ogg_uint16_t; typedef int32_t ogg_int32_t; typedef uint32_t ogg_uint32_t; typedef int64_t ogg_int64_t; typedef uint64_t ogg_uint64_t;
")
set(V ${vorbis_SOURCE_DIR}/lib)
add_library(codificar STATIC ${CMAKE_CURRENT_LIST_DIR}/codificar.cpp ${ogg_SOURCE_DIR}/src/bitwise.c ${ogg_SOURCE_DIR}/src/framing.c
  ${V}/mdct.c ${V}/smallft.c ${V}/block.c ${V}/envelope.c ${V}/window.c ${V}/lsp.c ${V}/lpc.c ${V}/analysis.c ${V}/synthesis.c ${V}/psy.c ${V}/info.c
  ${V}/floor1.c ${V}/floor0.c ${V}/res0.c ${V}/mapping0.c ${V}/registry.c ${V}/codebook.c ${V}/sharedbook.c ${V}/lookup.c ${V}/bitrate.c ${V}/vorbisenc.c)
target_include_directories(codificar PUBLIC ${CMAKE_CURRENT_LIST_DIR} PRIVATE ${CMAKE_CURRENT_BINARY_DIR}/ogg_tipos ${ogg_SOURCE_DIR}/include ${vorbis_SOURCE_DIR}/include ${V})
target_compile_features(codificar PRIVATE cxx_std_17)
set_target_properties(codificar PROPERTIES POSITION_INDEPENDENT_CODE ON C_VISIBILITY_PRESET hidden CXX_VISIBILITY_PRESET hidden)
if(MSVC)
  target_compile_options(codificar PRIVATE /w)
  set_property(TARGET codificar PROPERTY MSVC_RUNTIME_LIBRARY "MultiThreaded")
else()
  target_compile_options(codificar PRIVATE -w -O2)
endif()
