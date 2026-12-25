# Decodificadores de dominio público: dr_libs (WAV, AIFF, FLAC y MP3) y stb_vorbis (Ogg Vorbis).
include(FetchContent)
FetchContent_Declare(dr_libs URL https://github.com/mackron/dr_libs/archive/dfbebc36e7a17a0f9511798c1bd77d96f0e74413.tar.gz
  URL_HASH SHA256=3b985f8c14fd34718ba209f8df265f49bdbd0800e51b6fec559e4ecfd98d2261 SOURCE_SUBDIR no_compilar)
FetchContent_Declare(stb URL https://github.com/nothings/stb/archive/21866938dc8288aec83f31bb02e655a0d3847cd7.tar.gz
  URL_HASH SHA256=53acae7521c3456309e5ca44a738819040e2c458b1a8e808d2950abbea5e146c SOURCE_SUBDIR no_compilar)
FetchContent_MakeAvailable(dr_libs stb)
add_library(decodificar STATIC ${CMAKE_CURRENT_LIST_DIR}/decodificar.cpp)
target_include_directories(decodificar PUBLIC ${CMAKE_CURRENT_LIST_DIR} PRIVATE ${dr_libs_SOURCE_DIR} ${stb_SOURCE_DIR})
target_link_libraries(decodificar PUBLIC auroralab_motor)
set_target_properties(decodificar PROPERTIES POSITION_INDEPENDENT_CODE ON CXX_EXTENSIONS OFF)
if(MSVC)
  target_compile_options(decodificar PRIVATE /w)
else()
  # Un archivo dañado puede desbordar una suma: que dé la vuelta en vez de quedar sin definir.
  target_compile_options(decodificar PRIVATE -w -O2 -fwrapv)
endif()
