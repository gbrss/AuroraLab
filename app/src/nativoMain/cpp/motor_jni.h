#pragma once
#include <jni.h>

#include "auroralab/Engine.h"

/** El motor que suena por los parlantes. */
auroralab::Motor& motorVivo();

#define JNI(tipo, nombre) extern "C" JNIEXPORT tipo JNICALL Java_cl_kadmiel_auroralab_Jni_##nombre
