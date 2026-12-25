<div align="center">

<img src="docs/portada.png" alt="AuroraLab, estudio de música libre para Android" width="100%">

# AuroraLab

**Un estudio de música completo en el teléfono, con motor de audio propio y código abierto.**<br>
Gratis, sin cuentas, sin anuncios y sin conexión.

[![Descargar el APK](https://img.shields.io/badge/⬇_Descargar_el_APK-Android_8_o_superior-2dd4bf?style=for-the-badge)](https://kadmiel.cl/descargar/auroralab-android)
[![Probar en el navegador](https://img.shields.io/badge/▶_Tocar_en_el_navegador-kadmiel.cl%2FAuroraLab-a855f7?style=for-the-badge)](https://kadmiel.cl/AuroraLab)

![Versión](https://img.shields.io/badge/versión-0.1.0_de_prueba-a855f7)
[![Licencia GPL-3.0](https://img.shields.io/badge/licencia-GPL--3.0-2dd4bf)](LICENSE)
![C++17](https://img.shields.io/badge/motor-C++17-00599c?logo=cplusplus&logoColor=white)
![Kotlin](https://img.shields.io/badge/interfaz-Kotlin-7f52ff?logo=kotlin&logoColor=white)
[![Motor](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/motor.yml)
[![App](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml/badge.svg)](https://github.com/gbrss/AuroraLab/actions/workflows/app.yml)

[Características](#-características) · [Capturas](#-capturas) · [Guía de uso](#-guía-de-uso) · [Hoja de ruta](#-hoja-de-ruta) · [Desarrollo](#-desarrollo) · [Arquitectura](#-arquitectura) · [Licencia](#-licencia)

</div>

---

> **Versión de prueba.** Por ahora trae una máquina, Ácida. Las demás están en la [hoja de ruta](#-hoja-de-ruta).

## ✨ Características

| | |
| --- | --- |
| 🎛️ **Ácida** | Bajo de filtro resonante: cuatro ondas, envolvente, acento, vaivén, saturación y deslizamiento |
| 🎼 **Patrones** | 64 patrones de 1 a 8 compases, con notas de cualquier largo y fuerza propia |
| ✏️ **Editor táctil** | Dibujar, elegir, copiar, pegar, imán, zoom y 80 pasos de deshacer |
| ⏺️ **Grabación en vivo** | Compensa la latencia de la salida de audio y ajusta las notas a la rejilla |
| 🎹 **Controlador USB** | Reconoce teclados MIDI al conectarlos y asigna sus perillas con un toque |
| 💾 **Presets** | Guardar, importar, exportar y compartir como un archivo pequeño y legible |
| 🥁 **Ritmo** | Tempo de 60 a 200 BPM, marcación por toques, metrónomo y shuffle |
| ⚡ **Baja latencia** | Oboe, con AAudio u OpenSL ES a elección |
| 🔒 **Privado** | No pide permisos ni usa internet |

## 📸 Capturas

<div align="center">

### Ácida

<img src="docs/acida.png" alt="Panel de Ácida con perillas, patrones y teclado" width="760">

### Editor de patrones

<img src="docs/editor.png" alt="Editor de notas con herramientas y fuerza" width="760">

### Presets

<img src="docs/presets.png" alt="Lista de presets con importar, exportar y compartir" width="760">

</div>

## 🚀 Guía de uso

1. Descarga el APK desde [kadmiel.cl/AuroraLab](https://kadmiel.cl/AuroraLab) y ábrelo. Android pedirá permiso para instalar apps de ese origen.
2. Pulsa **Reproducir**, mueve las perillas y elige otros presets con las flechas.
3. Entra en **Editar** para cambiar las notas.

| Gesto | Acción |
| --- | --- |
| Arrastrar una perilla | Cambiar su valor |
| Doble toque en una perilla | Volver al valor inicial |
| Deslizar el nombre del preset | Preset anterior o siguiente |
| Tocar la rejilla | Crear una nota |
| Arrastrar una nota, o su borde derecho | Moverla, o cambiar su largo |
| Doble toque en una nota | Borrarla |
| Arrastrar la columna de notas | Subir o bajar la vista |

### 🎹 Conectar un controlador

1. Conéctalo por USB. Si el teléfono lo necesita, usa un adaptador OTG.
2. Abre **MIDI**: aparecerá solo.
3. Para usar sus perillas, pulsa **Asignar una perilla**, toca una de Ácida y mueve la del controlador.

### 💾 Formato de los presets

Un archivo `.aurora` es texto JSON. Cada parámetro va de 0 a 1 y los que falten toman su valor inicial.

```json
{
  "formato": "auroralab-preset",
  "version": 1,
  "maquina": "acida",
  "nombre": "Mi bajo",
  "parametros": { "corte": 0.34, "resonancia": 0.68, "onda": 0 }
}
```

## 🗺️ Hoja de ruta

- [x] Motor de audio, Ácida, patrones, controlador USB y presets
- [ ] Pulso (batería) y Prisma (sintetizador polifónico)
- [ ] Mezclador, efectos y canciones
- [ ] Importar canciones desde archivos MIDI
- [ ] Exportar a WAV
- [ ] Versiones para Windows y Linux
- [ ] Inglés, francés, portugués, alemán y ruso

## 🛠️ Desarrollo

**El motor**, sin Android:

```bash
cmake -S engine -B build -DCMAKE_BUILD_TYPE=Release
cmake --build build
ctest --test-dir build --output-on-failure
```

**La app**, con JDK 17 y el SDK de Android:

```bash
./gradlew :app:assemblePrueba     # APK en app/build/outputs/apk/prueba
./gradlew :app:desktopTest        # pruebas de la interfaz
./gradlew :app:capturas           # dibuja las pantallas en docs/
```

En cada cambio, GitHub Actions prueba el motor en Linux y Windows, compila el APK y lo usa en Android 11, 14 y 15 emulados con un controlador MIDI virtual.

> `gradle/prueba.jks` es una clave **pública**, solo para que las versiones de prueba se actualicen entre sí. No firmes con ella nada que vayas a distribuir como definitivo.

## 🧩 Arquitectura

```text
engine/                 Motor en C++17, sin dependencias
  include/auroralab/    API pública
  src/                  Voz de Ácida, secuenciador, mezcla y MIDI
  web/                  El mismo motor en WebAssembly, para tocar Ácida en el navegador
  tests/                Afinación, aliasing, ritmo, MIDI e hilos
app/src/
  commonMain/           Estado e interfaz (Compose Multiplatform)
  androidMain/          Oboe, MIDI USB, archivos y puente JNI
  desktopMain/          Capturas de la interfaz
herramientas/           Prueba en Android y controlador virtual
```

- El hilo de audio no reserva memoria ni espera a otros hilos: recibe órdenes por colas.
- Los osciladores usan PolyBLEP y el filtro trabaja al doble de frecuencia para reducir el aliasing.
- El secuenciador ubica cada nota en su muestra exacta, sin depender del tamaño del búfer.

## 📄 Licencia

Copyright © 2026 [Kadmiel Software](https://kadmiel.cl). AuroraLab es software libre bajo la [GPL-3.0](LICENSE): puedes usarlo, estudiarlo, modificarlo y compartirlo, manteniendo la misma licencia.

Usa [Oboe](https://github.com/google/oboe) y [Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform) (Apache 2.0) y la tipografía [Saira](https://github.com/Omnibus-Type/Saira) ([OFL](docs/LICENCIA-Saira.txt)).

AuroraLab es un proyecto independiente. Todo su código, sonidos y gráficos son propios.
